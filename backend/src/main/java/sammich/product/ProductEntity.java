package sammich.product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Row of the table product. It stays inside this package, others use {@link Product}. */
@Entity
@Table(name = "product")
class ProductEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	private String name;

	private String brand;

	@Enumerated(EnumType.STRING)
	private Basis basis;

	private BigDecimal kcal;

	private BigDecimal protein;

	private BigDecimal carbs;

	private BigDecimal fat;

	private BigDecimal fibre;

	private BigDecimal polyols;

	private BigDecimal servingSize;

	private Instant createdAt;

	private Instant updatedAt;

	protected ProductEntity() {
	}

	ProductEntity(Instant createdAt) {
		this.createdAt = createdAt;
	}

	void setValues(String name, String brand, Basis basis, Nutrients per100, BigDecimal servingSize,
			Instant updatedAt) {
		this.name = name;
		this.brand = brand;
		this.basis = basis;
		this.kcal = per100.kcal();
		this.protein = per100.protein();
		this.carbs = per100.carbs();
		this.fat = per100.fat();
		this.fibre = per100.fibre();
		this.polyols = per100.polyols();
		this.servingSize = servingSize;
		this.updatedAt = updatedAt;
	}

	Product toProduct() {
		return new Product(this.id, this.name, this.brand, this.basis,
				new Nutrients(this.kcal, this.protein, this.carbs, this.fat, this.fibre, this.polyols),
				this.servingSize);
	}

}
