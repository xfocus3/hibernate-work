package org.hibernate.processor.test.integ.test;

import java.util.List;

import org.hibernate.processor.test.integ.model.Product;
import org.hibernate.processor.test.integ.repository.PriceTitles;
import org.hibernate.processor.test.integ.repository.PriceProjection;
import org.hibernate.processor.test.integ.repository._PriceProjection;
import org.hibernate.processor.test.integ.repository._PriceTitles;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DomainModel(annotatedClasses = { Product.class, PriceTitles.class, PriceProjection.class })
@SessionFactory
class ProjectionOrderTest {
	private static final List<String> ASC = List.of( "Cherry", "Banana", "Apple" );
	private static final List<String> DESC = List.of( "Apple", "Banana", "Cherry" );

	@BeforeEach
	void seed(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.persist( new Product( 1L, "Banana", 20.0, 1.0 ) );
			session.persist( new Product( 2L, "Apple", 30.0, 1.0 ) );
			session.persist( new Product( 3L, "Cherry", 10.0, 1.0 ) );
		} );
	}

	@AfterEach
	void clean(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	void explicitOrder(SessionFactoryScope scope) {
		scope.inStatelessTransaction( session -> {
			assertEquals( ASC, new _PriceTitles( session ).explicit() );
			assertEquals( ASC, new _PriceProjection( session ).explicit() );
		} );
	}

	@Test
	void withPrimary(SessionFactoryScope scope) {
		scope.inStatelessTransaction( session -> {
			var repo = new _PriceTitles( session );
			assertEquals( ASC, repo.ascending() );
			assertEquals( DESC, repo.descending() );
		} );
	}

	@Test
	void withoutPrimary(SessionFactoryScope scope) {
		scope.inStatelessTransaction( session -> {
			var repo = new _PriceProjection( session );
			assertEquals( ASC, repo.ascending() );
			assertEquals( DESC, repo.descending() );
		} );
	}

	@Test
	void parameterizedOrdering(SessionFactoryScope scope) {
		scope.inStatelessTransaction( session -> {
			var expected = List.of( "Banana", "Apple" );
			assertEquals( expected, new _PriceProjection( session ).above( 15.0 ) );
			assertEquals( expected, new _PriceTitles( session ).above( 15.0 ) );
		} );
	}

	@Test
	void entityOrdering(SessionFactoryScope scope) {
		scope.inStatelessTransaction( session -> {
			var repo = new _PriceTitles( session );
			assertEquals( ASC, repo.entities().stream().map( Product::getName ).toList() );
		} );
	}
}
