package org.hibernate.orm.test.schemavalidation;

import java.util.Map;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.boot.MetadataSources;
import org.hibernate.cfg.SchemaToolingSettings;
import org.hibernate.dialect.H2Dialect;
import org.hibernate.dialect.OracleDialect;
import org.hibernate.tool.schema.spi.SchemaManagementToolCoordinator;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.util.ServiceRegistryUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@RequiresDialect(H2Dialect.class)
@RequiresDialect(OracleDialect.class)
@DomainModel(annotatedClasses = EnumAdditionSchemaUpdateTest.Original.class)
@SessionFactory
class EnumAdditionSchemaUpdateTest {
	@Test
	void preservesRowsAndAcceptsAddedValue(SessionFactoryScope scope) {
		final var original = new Original();
		original.id = 1;
		original.phase = Before.B;
		scope.inTransaction( session -> session.persist( original ) );
		try ( var registry = ServiceRegistryUtil.serviceRegistryBuilder()
				.applySetting( SchemaToolingSettings.HBM2DDL_HALT_ON_ERROR, true )
				.build() ) {
			final var expanded = new MetadataSources( registry ).addAnnotatedClass( Expanded.class ).buildMetadata();
			SchemaManagementToolCoordinator.process(
					expanded, registry, Map.of( SchemaToolingSettings.HBM2DDL_AUTO, "update" ), null
			);
		}
		scope.inTransaction( session -> session.doWork( connection -> {
			try ( var statement = connection.createStatement() ) {
				try ( var rows = statement.executeQuery( "select phase from enum_update19139 where id = 1" ) ) {
					assertTrue( rows.next() );
					assertEquals( "B", rows.getString( 1 ) );
				}
				assertEquals( 1, statement.executeUpdate( "insert into enum_update19139 (id, phase) values (2, 'C')" ) );
			}
		} ) );
	}

	enum Before { A, B }
	enum After { A, B, C, D }

	@Entity(name = "UpdateOriginal")
	@Table(name = "enum_update19139")
	static class Original {
		@Id int id;
		@Enumerated(EnumType.STRING)
		@Column(name = "phase")
		Before phase;
	}

	@Entity(name = "UpdateExpanded")
	@Table(name = "enum_update19139")
	static class Expanded {
		@Id int id;
		@Enumerated(EnumType.STRING)
		@Column(name = "phase")
		After phase;
	}
}
