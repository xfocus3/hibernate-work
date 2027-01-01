package org.hibernate.orm.test.schemavalidation;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.dialect.H2Dialect;
import org.hibernate.dialect.OracleDialect;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@RequiresDialect(H2Dialect.class)
@RequiresDialect(OracleDialect.class)
@DomainModel(annotatedClasses = EnumAdditionValidationTest.Original.class)
@SessionFactory
class EnumAdditionMetadataTest {
	@Test
	void doesJdbcTypeNameExposeTheValues(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.doWork( connection -> {
			try ( var rows = connection.getMetaData().getColumns(
					null, connection.getSchema(), "ENUM19139", "PHASE" ) ) {
				assertTrue( rows.next() );
				final String typeName = rows.getString( "TYPE_NAME" );
				assertFalse( rows.next() );
				assertTrue( typeName.contains( "'A'" ) && typeName.contains( "'B'" ), typeName );
			}
		} ) );
	}

	@Test
	void catalogExposesOriginalValues(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.doWork( connection -> {
			if ( "H2".equals( connection.getMetaData().getDatabaseProductName() ) ) {
				final String sql = "select value_name from information_schema.enum_values "
						+ "where object_schema = current_schema and object_name = 'ENUM19139' "
						+ "and object_type = 'TABLE' order by value_ordinal";
				final List<String> labels = new ArrayList<>();
				try ( var statement = connection.createStatement(); var rows = statement.executeQuery( sql ) ) {
					while ( rows.next() ) {
						labels.add( rows.getString( 1 ) );
					}
				}
				assertEquals( List.of( "A", "B" ), labels );
			}
			else {
				final String sql = "select search_condition_vc from user_constraints "
						+ "where table_name = 'ENUM19139' and constraint_type = 'C'";
				boolean found = false;
				try ( var statement = connection.createStatement(); var rows = statement.executeQuery( sql ) ) {
					while ( rows.next() ) {
						final String condition = rows.getString( 1 );
						if ( condition.contains( "'A'" ) && condition.contains( "'B'" ) ) {
							assertFalse( condition.contains( "'C'" ) || condition.contains( "'D'" ) );
							found = true;
						}
					}
				}
				assertTrue( found );
			}
		} ) );
	}
}
