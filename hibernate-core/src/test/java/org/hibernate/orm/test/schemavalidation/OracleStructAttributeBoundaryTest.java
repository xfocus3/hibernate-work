package org.hibernate.orm.test.schemavalidation;

import jakarta.persistence.Column;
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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@RequiresDialect(OracleDialect.class)
@DomainModel(annotatedClasses = OracleStructAttributeBoundaryTest.Original.class)
@SessionFactory
class OracleStructAttributeBoundaryTest {
	@Test
	void preservesQuotedCase(SessionFactoryScope scope) {
		scope.getSessionFactory();
		validate( Original.class );
	}

	@Test
	void rejectsDifferentCase(SessionFactoryScope scope) {
		scope.getSessionFactory();
		final var failure = assertThrows( SchemaManagementException.class, () -> validate( WrongCase.class ) );
		assertTrue( failure.getMessage().contains( "MixedCase" ) );
		assertTrue( failure.getMessage().contains( "MIXEDCASE" ) );
	}

	@Test
	void rejectsMissingAttribute(SessionFactoryScope scope) {
		scope.getSessionFactory();
		final var failure = assertThrows( SchemaManagementException.class, () -> validate( Incomplete.class ) );
		assertTrue( failure.getMessage().contains( "wrong attributes for structured type" ) );
		assertTrue( failure.getMessage().contains( "ZETA" ) );
	}

	private static void validate(Class<?> type) {
		try ( var registry = ServiceRegistryUtil.serviceRegistryBuilder().build() ) {
			new SchemaValidator().validate( new MetadataSources( registry ).addAnnotatedClass( type ).buildMetadata() );
		}
	}

	@Entity(name = "BoundaryOriginal")
	@Table(name = "boundary_rows16156")
	static class Original {
		@Id int id;
		@Struct(name = "boundary_pair16156") Pair payload;
	}

	@Entity(name = "BoundaryWrongCase")
	@Table(name = "boundary_rows16156")
	static class WrongCase {
		@Id int id;
		@Struct(name = "boundary_pair16156") UnquotedPair payload;
	}

	@Entity(name = "BoundaryIncomplete")
	@Table(name = "boundary_rows16156")
	static class Incomplete {
		@Id int id;
		@Struct(name = "boundary_pair16156") Single payload;
	}

	@Embeddable
	static class Pair {
		@Column(name = "\"MixedCase\"") String alpha;
		String zeta;
	}

	@Embeddable
	static class UnquotedPair {
		@Column(name = "MixedCase") String alpha;
		String zeta;
	}

	@Embeddable
	static class Single {
		@Column(name = "\"MixedCase\"") String alpha;
	}
}
