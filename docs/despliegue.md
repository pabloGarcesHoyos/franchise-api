# Despliegue en AWS con Terraform

[Volver al README](../README.md)

El código está en `deployment/terraform`, separado por responsabilidad (`atlas`, `ecr`, `iam`, `ssm`, `compute`, `outputs`). Crea:

- En MongoDB Atlas: el proyecto `franchise-api`, un cluster M0 en AWS `US_EAST_1`, un usuario con `readWrite` solo sobre la base `franchises` y una access list que solo admite la Elastic IP de la instancia.
- En AWS:
  - un repositorio ECR con escaneo al subir, retención de las últimas 5 imágenes y expiración de las imágenes sin tag al día siguiente;
  - la URI de conexión como `SecureString` en SSM Parameter Store;
  - un rol de instancia con los permisos mínimos;
  - una instancia EC2 `t4g.micro` (arm64) con Amazon Linux 2023 en la VPC por defecto, con Elastic IP y un Security Group que solo abre el puerto 8080.

Al arrancar, la instancia instala Docker y registra el servicio systemd `franchise-api`. El servicio:

1. Hace login en ECR.
2. Lee la URI desde SSM.
3. Descarga la imagen `latest`.
4. La ejecuta en el puerto 8080.

Si falla, por ejemplo porque todavía no hay imagen, systemd lo reintenta cada 30 segundos.

Requisitos: Terraform 1.9 o superior, AWS CLI v2, Docker y una cuenta de MongoDB Atlas. Los recursos de AWS pueden generar costo.

## 1. Preparar credenciales

- AWS: un perfil de AWS CLI llamado `franchise` con permisos para crear los recursos anteriores. Es el valor por defecto de la variable `aws_profile`, que puede cambiarse.
- MongoDB Atlas: una service account de la organización. Este despliegue se hizo con el rol Organization Owner; Organization Project Creator es una alternativa de menor privilegio que no se ha verificado con este código. La API Access List de la service account debe incluir la IP pública desde la que se ejecuta Terraform, porque Atlas rechaza las llamadas de su API desde direcciones que no estén en esa lista. Las credenciales y el identificador de la organización se pasan solo por variables de entorno:

```bash
export MONGODB_ATLAS_CLIENT_ID=...
export MONGODB_ATLAS_CLIENT_SECRET=...
export TF_VAR_atlas_org_id=...
```

Ninguna credencial va en el código, en archivos `.tfvars` ni en el repositorio.

## 2. Crear la infraestructura

```bash
cd deployment/terraform
terraform init
terraform plan
terraform apply
```

`terraform apply` muestra el plan y pide confirmación. Al terminar imprime tres valores, que también se pueden consultar con `terraform output`:

```
api_url            = "http://<elastic-ip>:8080"
ecr_repository_url = "<cuenta>.dkr.ecr.us-east-1.amazonaws.com/franchise-api"
swagger_ui_url     = "http://<elastic-ip>:8080/swagger-ui/index.html"
```

## 3. Subir la imagen

La instancia es arm64, así que la imagen se construye para esa plataforma. Desde `deployment/terraform`:

```bash
REGISTRY=$(terraform output -raw ecr_repository_url)
cd ../..

aws ecr get-login-password --profile franchise --region us-east-1 \
  | docker login --username AWS --password-stdin "${REGISTRY%%/*}"

docker build --platform linux/arm64 -f deployment/Dockerfile -t "${REGISTRY}:latest" .
docker push "${REGISTRY}:latest"
```

En el primer despliegue no hace falta nada más: el servicio de la instancia toma la imagen en su siguiente reintento, normalmente en menos de un minuto.

## 4. Verificar

Desde `deployment/terraform`:

```bash
curl "$(terraform output -raw api_url)/actuator/health"
```

Respuesta esperada: `{"groups":["liveness","readiness"],"status":"UP"}`.

## Publicar una versión nueva

Después de subir una imagen nueva con el mismo tag, se reinicia el servicio a través de SSM. Así no hace falta acceso SSH, que no existe:

```bash
INSTANCE_ID=$(aws ec2 describe-instances --profile franchise --region us-east-1 \
  --filters Name=tag:Name,Values=franchise-api Name=instance-state-name,Values=running \
  --query 'Reservations[0].Instances[0].InstanceId' --output text)

aws ssm send-command --profile franchise --region us-east-1 \
  --instance-ids "$INSTANCE_ID" \
  --document-name AWS-RunShellScript \
  --parameters 'commands=["systemctl restart franchise-api"]'
```

## Eliminar todo

Desde `deployment/terraform`:

```bash
terraform destroy
```

Elimina todos los recursos de AWS y de Atlas, incluido el cluster con sus datos. El repositorio ECR se borra aunque tenga imágenes (`force_delete`).

## Seguridad

- **Secretos:** no hay secretos en el repositorio.
  - Las credenciales de Atlas llegan por variables de entorno.
  - La contraseña de la base de datos la genera Terraform: 32 caracteres alfanuméricos.
  - La URI completa se guarda cifrada en SSM Parameter Store con la clave administrada `aws/ssm`.
- **Estado de Terraform:** `terraform.tfstate` es local y está excluido de Git, pero contiene la contraseña y la URI. Hay que protegerlo como un secreto.
- **Rol de la instancia:** solo puede leer el parámetro de su URI y descargar imágenes de su propio repositorio ECR.
  - Tiene `AmazonSSMManagedInstanceCore` para administrarla con Session Manager.
  - Esa política concede lectura de parámetros sobre `*`, por eso el rol agrega un `Deny` explícito sobre cualquier otro parámetro.
  - No necesita `kms:Decrypt`: la clave `aws/ssm` ya lo permite a la cuenta cuando la llamada pasa por SSM.
- **Instancia:**
  - Sin llave SSH y sin puerto 22. El Security Group solo admite tráfico entrante en el 8080.
  - IMDSv2 obligatorio y disco raíz cifrado.
  - La URI se entrega al contenedor con un archivo en `/run` con permisos `600`, no como argumento visible en la lista de procesos.
- **Contenedor:**
  - Corre con un usuario sin privilegios (uid 10001) sobre una imagen JRE Alpine, con los paquetes del sistema actualizados al construirla.
  - ECR escanea cada imagen al subirla.
  - El contexto de build es una lista blanca, así que solo se envía el código necesario.
- **MongoDB Atlas:** el usuario de la aplicación solo tiene `readWrite` sobre `franchises` y la access list solo admite la Elastic IP de la instancia.
- **Cabeceras HTTP:** las respuestas incluyen `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `Cache-Control: no-store`, `Referrer-Policy` y `Strict-Transport-Security`, y no incluyen la cabecera `Server`. La política de contenido es estricta en toda la API y solo se relaja para Swagger UI y `/v3/api-docs`, que necesitan estilos en línea e imágenes `data:`.
- **Errores:** los errores inesperados responden con un mensaje genérico. El detalle queda solo en el log.
- **Actuator:** solo se expone `/actuator/health` (con `liveness` y `readiness`). No hay endpoints de métricas, entorno ni beans publicados.
- **Análisis estático de la infraestructura:** trivy y checkov reportan hallazgos que se aceptan para el alcance de la prueba:
  - Salida a cualquier IP desde la instancia: hace falta para ECR, SSM y MongoDB Atlas, cuyas direcciones no son fijas.
  - Tags mutables en ECR: el despliegue usa el tag `latest`, que se sobrescribe en cada versión.
  - Cifrado con la clave administrada por AWS en ECR y SSM, en lugar de una clave KMS propia, que tendría costo.
  - Sin monitoreo detallado de EC2 ni instancia optimizada para EBS, que no aplican a una `t4g.micro` de prueba.
  - El aviso de credenciales en `ssm.tf` es un falso positivo: corresponde al formato `%s:%s@` con el que se arma la URI, no a un secreto.
