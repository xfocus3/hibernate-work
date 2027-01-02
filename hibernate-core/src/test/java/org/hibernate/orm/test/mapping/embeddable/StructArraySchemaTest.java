package org.hibernate.orm.test.mapping.embeddable;

import java.sql.Connection;
import java.sql.SQLException;

import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Struct;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@JiraKey("HHH-19545")
@RequiresDialect(PostgreSQLDialect.class)
@DomainModel(annotatedClasses = StructArraySchemaTest.Entry.class)
@SessionFactory(exportSchema = false)
class StructArraySchemaTest {
	@Embeddable
	@Struct(name = "hhh19545_event")
	public static class Event {
		String code;
	}

	@Entity(name = "SchemaEntry")
	@Table(name = "hhh19545_entries")
	public static class Entry {
		@Id int id;
		@Embedded Event[] events;
	}

	@Test
	void schemaSwitch(SessionFactoryScope scope) {
		scope.inSession( session -> {
			var tx = session.beginTransaction();
			try {
				var connection = session.doReturningWork( c -> c );
				for ( int i = 1; i <= 2; i++ ) {
					final int id = i;
					session.doWork( c -> {
						assertSame( connection, c );
						String schema = "hhh19545_s" + id;
						try ( var st = c.createStatement() ) {
							st.execute( "create schema " + schema );
							c.setSchema( schema );
							assertEquals( schema, c.getSchema() );
							st.execute( "create type hhh19545_event as (code text)" );
							st.execute( "create type hhh19545_control as (code text)" );
							st.execute( "create type hhh19545_qualified as (code text)" );
							st.execute( "create table hhh19545_entries(id integer primary key, events hhh19545_event[])" );
						}
						System.out.println( "Driver version=" + c.getMetaData().getDriverVersion() );
						String simple = typeSchema( c, "hhh19545_control" );
						String qualified = typeSchema( c, schema + ".hhh19545_qualified" );
						System.out.println( "JDBC schema=" + schema + " simple=" + simple + " qualified=" + qualified );
						if ( id == 1 ) {
							assertEquals( schema, qualified );
							assertEquals( schema, simple );
						}
					} );
					var entry = new Entry();
					entry.id = id;
					var event = new Event();
					event.code = "event" + id;
					entry.events = new Event[] { event };
					session.persist( entry );
					session.flush();
					session.doWork( c -> {
						try ( var st = c.createStatement();
								var rs = st.executeQuery( "select id, (events[1]).code from hhh19545_entries" ) ) {
							assertTrue( rs.next() );
							assertEquals( id, rs.getInt( 1 ) );
							assertEquals( event.code, rs.getString( 2 ) );
							assertFalse( rs.next() );
							System.out.println( "Verified ORM row " + id );
						}
					} );
				}
			}
			finally {
				tx.rollback();
			}
		} );
	}

	private static String typeSchema(Connection connection, String type) throws SQLException {
		var value = connection.createArrayOf( type, new String[] { "(test)" } );
		try ( var statement = connection.prepareStatement(
				"select n.nspname from pg_type t join pg_namespace n on n.oid=t.typnamespace where t.oid=pg_typeof(?)::oid" ) ) {
			statement.setArray( 1, value );
			try ( var rs = statement.executeQuery() ) {
				assertTrue( rs.next() );
				return rs.getString( 1 );
			}
		}
		finally {
			value.free();
		}
	}
}
