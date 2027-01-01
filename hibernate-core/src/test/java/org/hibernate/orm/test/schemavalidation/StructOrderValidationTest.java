package org.hibernate.orm.test.schemavalidation;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Struct;
import org.hibernate.boot.MetadataSources;
import org.hibernate.dialect.OracleDialect;
import org.hibernate.tool.hbm2ddl.SchemaValidator;
import org.hibernate.tool.schema.spi.SchemaManagementException;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.util.ServiceRegistryUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@RequiresDialect(OracleDialect.class)
@DomainModel(annotatedClasses = StructOrderValidationTest.Original.class)
@SessionFactory
class StructOrderValidationTest {
	@Test
	void validatesMatchingOrder(SessionFactoryScope scope) {
		scope.getSessionFactory();
		validate( Original.class );
	}

	@Test
	void rejectsReversedOrder(SessionFactoryScope scope) {
		scope.getSessionFactory();
		assertThrows( SchemaManagementException.class, () -> validate( Reversed.class ) );
	}

	@Test
	void jdbcOrder(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.doWork( connection -> {
			final List<String> names = new ArrayList<>();
			try ( var rows = connection.getMetaData().getAttributes(
					null, connection.getSchema(), "PAIR16156", "%" ) ) {
				while ( rows.next() ) {
					names.add( rows.getInt( "ORDINAL_POSITION" ) + ":" + rows.getString( "ATTR_NAME" ) );
				}
			}
			assertEquals( List.of( "1:ZETA", "2:ALPHA" ), names );
		} ) );
	}

	private static void validate(Class<?> type) {
		try ( var registry = ServiceRegistryUtil.serviceRegistryBuilder().build() ) {
			final var metadata = new MetadataSources( registry ).addAnnotatedClass( type ).buildMetadata();
			new SchemaValidator().validate( metadata );
		}
	}

	@Entity(name = "PairOriginal")
	@Table(name = "rows16156")
	static class Original {
		@Id int id;
		@Struct(name = "pair16156", attributes = { "zeta", "alpha" }) Pair payload;
	}

	@Entity(name = "PairReversed")
	@Table(name = "rows16156")
	static class Reversed {
		@Id int id;
		@Struct(name = "pair16156", attributes = { "alpha", "zeta" }) Pair payload;
	}

	@Embeddable
	static class Pair {
		String alpha;
		String zeta;
	}
}
