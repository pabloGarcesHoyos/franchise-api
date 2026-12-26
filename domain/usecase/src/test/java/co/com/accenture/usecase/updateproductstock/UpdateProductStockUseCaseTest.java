package co.com.accenture.usecase.updateproductstock;

import co.com.accenture.model.exception.BusinessError;
import co.com.accenture.model.exception.BusinessException;
import co.com.accenture.model.product.Product;
import co.com.accenture.model.product.gateways.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UpdateProductStockUseCaseTest {

    private final Product existing = Product.builder().id("p1").branchId("b1").name("Burger").stock(10).build();

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private UpdateProductStockUseCase useCase;

    @Test
    void shouldUpdateOnlyTheStock() {
        Product saved = Product.builder().id("p1").branchId("b1").name("Burger").stock(25).build();
        when(productRepository.findById("p1")).thenReturn(Mono.just(existing));
        when(productRepository.updateStock("p1", 25)).thenReturn(Mono.just(saved));

        StepVerifier.create(useCase.execute("p1", 25))
                .expectNext(saved)
                .verifyComplete();
    }

    @Test
    void shouldFailWithNotFoundAndNotSaveWhenProductDoesNotExist() {
        when(productRepository.findById("p1")).thenReturn(Mono.empty());

        StepVerifier.create(useCase.execute("p1", 25))
                .expectErrorSatisfies(error -> assertThat(((BusinessException) error).getError())
                        .isEqualTo(BusinessError.PRODUCT_NOT_FOUND))
                .verify();

        verify(productRepository, never()).updateStock(any(), anyInt());
    }

    @Test
    void shouldFailWithValidationErrorAndNotSaveWhenStockIsNegative() {
        when(productRepository.findById("p1")).thenReturn(Mono.just(existing));

        StepVerifier.create(useCase.execute("p1", -5))
                .expectErrorSatisfies(error -> assertThat(((BusinessException) error).getError())
                        .isEqualTo(BusinessError.INVALID_STOCK))
                .verify();

        verify(productRepository, never()).updateStock(any(), anyInt());
    }

    @Test
    void shouldFailWithValidationErrorAndNotSaveWhenStockIsMissing() {
        when(productRepository.findById("p1")).thenReturn(Mono.just(existing));

        StepVerifier.create(useCase.execute("p1", null))
                .expectErrorSatisfies(error -> assertThat(((BusinessException) error).getError())
                        .isEqualTo(BusinessError.INVALID_STOCK))
                .verify();

        verify(productRepository, never()).updateStock(any(), anyInt());
    }

    @Test
    void shouldFailWithNotFoundWhenProductIsDeletedBeforeTheUpdate() {
        when(productRepository.findById("p1")).thenReturn(Mono.just(existing));
        when(productRepository.updateStock("p1", 25)).thenReturn(Mono.empty());

        StepVerifier.create(useCase.execute("p1", 25))
                .expectErrorSatisfies(error -> assertThat(((BusinessException) error).getError())
                        .isEqualTo(BusinessError.PRODUCT_NOT_FOUND))
                .verify();
    }
}
