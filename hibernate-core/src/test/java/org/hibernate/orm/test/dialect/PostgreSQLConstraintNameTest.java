package org.hibernate.orm.test.dialect;

import java.sql.BatchUpdateException;
import java.sql.SQLException;

import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.exception.spi.ViolatedConstraintNameExtractor;
import org.hibernate.testing.orm.junit.Jira;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.abort;

@Jira("https://hibernate.atlassian.net/browse/HHH-20966")
class PostgreSQLConstraintNameTest {
	private final ViolatedConstraintNameExtractor extractor = new PostgreSQLDialect().getViolatedConstraintNameExtractor();

	@Test
	void localizedConstraintNames() throws ReflectiveOperationException {
		for ( String state : new String[] { "23505", "23514", "23503" } ) {
			final var failure = error( state, "nclé_1", "erreur de contrainte" );
			assertEquals( "clé_1", extractor.extractConstraintName( failure ) );
		}
	}

	@Test
	void localizedColumn() throws ReflectiveOperationException {
		final var failure = error( "23502", "cnom", "valeur nulle" );
		assertEquals( "nom", extractor.extractConstraintName( failure ) );
	}

	@Test
	void localizedBatch() throws ReflectiveOperationException {
		final var batch = new BatchUpdateException( "Lot en échec", "23505", new int[0] );
		batch.setNextException( error( "23505", "nuk_lot", "valeur en double" ) );
		assertEquals( "uk_lot", extractor.extractConstraintName( batch ) );
	}

	@Test
	void missingServerField() throws ReflectiveOperationException {
		final var failure = error( "23505", "", "violates unique constraint \"old_name\"" );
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

	// Construct a pgJDBC error response without changing the server locale or requiring pgJDBC to compile tests.
	private static SQLException error(String state, String field, String message) throws ReflectiveOperationException {
		try {
			final var type = Class.forName( "org.postgresql.util.ServerErrorMessage" );
			final var error = type.getConstructor( String.class )
					.newInstance( "SERROR\0C" + state + "\0M" + message + "\0" + field + "\0\0" );
			return (SQLException) Class.forName( "org.postgresql.util.PSQLException" )
					.getConstructor( type ).newInstance( error );
		}
		catch (ClassNotFoundException e) {
			return abort( "Requires the PostgreSQL JDBC driver" );
		}
	}
}
