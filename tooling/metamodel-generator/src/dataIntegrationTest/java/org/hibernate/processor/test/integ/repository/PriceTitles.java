package org.hibernate.processor.test.integ.repository;

import java.util.List;

import org.hibernate.processor.test.integ.model.Product;
import jakarta.data.repository.DataRepository;
import jakarta.data.repository.OrderBy;
import jakarta.data.repository.Query;
import jakarta.data.repository.Repository;

@Repository
public interface PriceTitles extends DataRepository<Product, Long> {
	@Query("select p.name from Product p")
	@OrderBy("price")
	List<String> ascending();

	@Query("select p.name from Product p")
	@OrderBy(value = "price", descending = true)
	List<String> descending();

	@Query("select p.name from Product p order by p.price")
	List<String> explicit();

	@Query("select p.name from Product p where p.price >= ?1")
	@OrderBy("price")
	List<String> above(double minimum);

	@Query("select p from Product p")
	@OrderBy("price")
	List<Product> entities();
}
