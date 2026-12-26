package co.com.accenture.model.product.gateways;

import co.com.accenture.model.product.Product;
import reactor.core.publisher.Mono;

public interface ProductRepository {

    Mono<Product> save(Product product);

    Mono<Product> findById(String id);

    Mono<Product> findByIdAndBranchId(String id, String branchId);

    Mono<Product> updateName(String id, String name);

    Mono<Product> updateStock(String id, int stock);

    Mono<Void> deleteById(String id);

    Mono<Product> findTopByStock(String branchId);
}
