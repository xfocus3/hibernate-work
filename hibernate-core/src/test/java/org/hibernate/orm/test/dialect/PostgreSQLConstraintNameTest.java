package org.hibernate.orm.test.dialect;

import java.sql.BatchUpdateException;
import java.sql.SQLException;

import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.engine.jdbc.connections.spi.ConnectionProvider;
import org.hibernate.exception.spi.ViolatedConstraintNameExtractor;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.ServiceRegistryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ServiceRegistry
@Jira("https://hibernate.atlassian.net/browse/HHH-20966")
class PostgreSQLConstraintNameTest {
	private final ViolatedConstraintNameExtractor extractor = new PostgreSQLDialect().getViolatedConstraintNameExtractor();

	@Test
	@RequiresDialect(value = PostgreSQLDialect.class, matchSubTypes = false)
	void localizedConstraintNames(ServiceRegistryScope scope) throws SQLException {
		for ( String state : new String[] { "23505", "23514", "23503" } ) {
			final var failure = error( scope, state, "message = 'erreur de contrainte', constraint = 'clé_1'" );
			assertEquals( "clé_1", extractor.extractConstraintName( failure ) );
		}
	}

	@Test
	@RequiresDialect(value = PostgreSQLDialect.class, matchSubTypes = false)
	void localizedColumn(ServiceRegistryScope scope) throws SQLException {
		final var failure = error( scope, "23502", "message = 'valeur nulle', column = 'nom'" );
		assertEquals( "nom", extractor.extractConstraintName( failure ) );
	}

	@Test
	@RequiresDialect(value = PostgreSQLDialect.class, matchSubTypes = false)
	void localizedBatch(ServiceRegistryScope scope) throws SQLException {
		final var batch = new BatchUpdateException( "Lot en échec", "23505", new int[0] );
		batch.setNextException( error( scope, "23505", "message = 'valeur en double', constraint = 'uk_lot'" ) );
		assertEquals( "uk_lot", extractor.extractConstraintName( batch ) );
	}

	@Test
	@RequiresDialect(value = PostgreSQLDialect.class, matchSubTypes = false)
	void missingServerField(ServiceRegistryScope scope) throws SQLException {
		final var failure = error( scope, "23505", "message = 'violates unique constraint \"old_name\"'" );
		assertEquals( "old_name", extractor.extractConstraintName( failure ) );
	}

	@Test
	void plainJdbcFallback() {
		final var failure = new SQLException( "null value in column \"id\"", "23502" );
		assertEquals( "id", extractor.extractConstraintName( failure ) );
		assertNull( extractor.extractConstraintName( new SQLException( "constraint \"unused\"", "22001" ) ) );
	}

	@Test
	void missingMessageDoesNotHideNextException() {
		final var batch = new SQLException( null, "23505" );
		batch.setNextException( new SQLException( "violates unique constraint \"uk_next\"", "23505" ) );
		assertEquals( "uk_next", extractor.extractConstraintName( batch ) );
	}

	// Exercise the server and driver without changing lc_messages or depending on pgJDBC at compile time.
	private static SQLException error(ServiceRegistryScope scope, String state, String fields) throws SQLException {
		final var provider = scope.getRegistry().requireService( ConnectionProvider.class );
		final var connection = provider.getConnection();
		try ( var statement = connection.createStatement() ) {
			final var sql = "do $$ begin raise exception using errcode = '" + state + "', " + fields + "; end $$";
			final var failure = assertThrows( SQLException.class, () -> statement.execute( sql ) );
			assertEquals( state, failure.getSQLState() );
			return failure;
		}
		finally {
			try {
				if ( !connection.getAutoCommit() ) {
					connection.rollback();
				}
			}
			finally {
				provider.closeConnection( connection );
			}
		}
	}
}
