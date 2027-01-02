package org.hibernate.orm.test.function.array;

import java.util.List;

import org.hibernate.dialect.function.array.ArraySetUnnestFunction;
import org.hibernate.dialect.function.array.HSQLArraySetFunction;
import org.hibernate.query.sqm.function.FunctionRenderer;
import org.hibernate.query.sqm.function.SelfRenderingFunctionSqlAstExpression;
import org.hibernate.sql.ast.spi.SqlAstNode;
import org.hibernate.sql.ast.spi.SqlAstWalker;

import org.hibernate.testing.orm.junit.JiraKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@JiraKey("HHH-18082")
public class ArraySetRenderingTest {
	@Test
	void unnest() {
		checkRendering( new ArraySetUnnestFunction() );
	}

	@Test
	void sequenceArray() {
		checkRendering( new HSQLArraySetFunction() );
	}

	private void checkRendering(FunctionRenderer renderer) {
		final var sql = new StringBuilder();
		final var source = new Fragment( sql, "source_array" );
		var result = source;
		for ( int i = 1; i <= 8; i++ ) {
			result = new Fragment( sql, renderer, List.of( result,
					new Fragment( sql, Integer.toString( i ) ), new Fragment( sql, "value_" + i ) ) );
		}
		result.accept( null );
		final String statement = sql.toString();
		assertEquals( 2, statement.split( "source_array", -1 ).length - 1 );
		assertEquals( 1, statement.split( "select ", -1 ).length - 1 );
		assertTrue( statement.contains( "order by i.idx" ) );
		assertTrue( statement.contains( "value_8" ) );
		assertTrue( statement.indexOf( "value_8" ) < statement.indexOf( "value_1" ) );
	}

	// Render nested function calls directly, without a driver or translator for the target dialect.
	private static class Fragment extends SelfRenderingFunctionSqlAstExpression<Object> {
		private final StringBuilder sql;

		Fragment(StringBuilder sql, String text) {
			this( sql, (appender, arguments, type, walker) -> appender.append( text ), List.of() );
		}

		Fragment(StringBuilder sql, FunctionRenderer renderer, List<? extends SqlAstNode> arguments) {
			super( "fragment", renderer, arguments, null, null );
			this.sql = sql;
		}

		@Override
		public void accept(SqlAstWalker walker) {
			renderToSql( sql::append, null, null );
		}
	}
}
