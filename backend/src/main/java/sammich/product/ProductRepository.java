package sammich.product;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ProductRepository extends JpaRepository<ProductEntity, UUID> {

}
