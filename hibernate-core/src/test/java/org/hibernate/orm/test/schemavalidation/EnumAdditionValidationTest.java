package org.hibernate.orm.test.schemavalidation;

import java.sql.SQLException;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.boot.MetadataSources;
import org.hibernate.dialect.H2Dialect;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

@RequiresDialect(H2Dialect.class)
@RequiresDialect(OracleDialect.class)
@DomainModel(annotatedClasses = EnumAdditionValidationTest.Original.class)
@SessionFactory
class EnumAdditionValidationTest {
	@Test
	void validatesExistingValues(SessionFactoryScope scope) {
		scope.getSessionFactory();
		validate( Original.class );
	}

	@Test
	void detectsMissingValues(SessionFactoryScope scope) {
		scope.getSessionFactory();
		assertThrows( SchemaManagementException.class, () -> validate( Expanded.class ) );
	}

	@Test
	void databaseAcceptsOldValueButRejectsAddition(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.doWork( connection -> {
			try ( var insert = connection.prepareStatement( "insert into enum19139 (id, phase) values (?, ?)" ) ) {
				insert.setInt( 1, 1 );
				insert.setString( 2, "B" );
				assertEquals( 1, insert.executeUpdate() );
				insert.setInt( 1, 2 );
				insert.setString( 2, "C" );
				final var failure = assertThrows( SQLException.class, insert::executeUpdate );
				assertTrue( failure.getSQLState().startsWith( "22" ) || failure.getSQLState().startsWith( "23" ),
						failure::getMessage );
			}
		} ) );
	}

	private static void validate(Class<?> type) {
		try ( var registry = ServiceRegistryUtil.serviceRegistryBuilder().build() ) {
			new SchemaValidator().validate( new MetadataSources( registry ).addAnnotatedClass( type ).buildMetadata() );
		}
	}

	enum Before { A, B }
	enum After { A, B, C, D }

	@Entity(name = "EnumOriginal")
	@Table(name = "enum19139")
	static class Original {
		@Id int id;
		@Enumerated(EnumType.STRING)
		@Column(name = "phase")
		Before phase;
	}

	@Entity(name = "EnumExpanded")
	@Table(name = "enum19139")
	static class Expanded {
		@Id int id;
		@Enumerated(EnumType.STRING)
		@Column(name = "phase")
		After phase;
	}
}
