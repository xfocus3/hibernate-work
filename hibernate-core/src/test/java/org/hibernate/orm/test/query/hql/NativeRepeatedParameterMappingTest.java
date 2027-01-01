package org.hibernate.orm.test.query.hql;

import org.hibernate.dialect.H2Dialect;
import org.hibernate.sql.spi.ParameterMarkerStrategy;

import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@RequiresDialect(H2Dialect.class)
@ServiceRegistry(services = @ServiceRegistry.Service(
		role = ParameterMarkerStrategy.class,
		impl = H2Dialect.OrdinalParameterMarkerStrategy.class
))
class NativeRepeatedParameterMappingTest extends RepeatedParameterMappingTest {

	@Test
	void explicitType(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var query = session.createSelectionQuery(
					"select id from ParamItem where converted = :v or plain = :v", Integer.class );
			assertThat( query.setParameter( "v", "one", String.class ).getResultList() )
					.containsExactlyInAnyOrder( 1, 2 );
		} );
	}

	@Test
	void emptyLiteral(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var query = session.createSelectionQuery(
					"select id from ParamItem where :v = '' or converted = :v", Integer.class );
			assertThat( query.setParameter( "v", "" ).getResultList() ).containsExactlyInAnyOrder( 1, 2 );
			assertThat( query.setParameter( "v", "two" ).getResultList() ).containsExactly( 2 );
		} );
	}

	@Test
	void nullThenNonNull(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var query = session.createSelectionQuery(
					"select id from ParamItem where :v is null or converted = :v or plain = :v", Integer.class );
			assertThat( query.setParameter( "v", null, String.class ).getResultList() ).containsExactlyInAnyOrder( 1, 2 );
			assertThat( query.setParameter( "v", "one" ).getResultList() ).containsExactlyInAnyOrder( 1, 2 );
			assertThat( query.setParameter( "v", "missing" ).getResultList() ).isEmpty();
		} );
	}
}
