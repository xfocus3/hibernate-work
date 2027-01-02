package org.hibernate.dialect.function.array;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.metamodel.model.domain.ReturnableType;
import org.hibernate.query.sqm.function.SelfRenderingFunctionSqlAstExpression;
import org.hibernate.sql.ast.spi.translation.SqlAstTranslator;
import org.hibernate.sql.spi.SqlAppender;
import org.hibernate.sql.ast.spi.SqlAstNode;
import org.hibernate.sql.ast.spi.query.expression.Expression;

/**
 * H2 requires a very special emulation, because {@code unnest} is pretty much useless,
 * due to https://github.com/h2database/h2database/issues/1815.
 * This emulation uses {@code array_get}, {@code array_length} and {@code system_range} functions to roughly achieve the same.
 */
public class H2ArraySetFunction extends ArraySetUnnestFunction {

	private final int maximumArraySize;

	public H2ArraySetFunction(int maximumArraySize) {
		this.maximumArraySize = maximumArraySize;
	}

	@Override
	public void render(
			SqlAppender sqlAppender,
			List<? extends SqlAstNode> sqlAstArguments,
			ReturnableType<?> returnType,
			SqlAstTranslator<?> walker) {
		// Render nested writes as a single pass. The outermost assignment wins for a repeated index.
		final var positions = new ArrayList<SqlAstNode>();
		var arguments = sqlAstArguments;
		Expression array;
		// Like array_agg, return null if the range has no rows.
		sqlAppender.append( "nullif(array(select case" );
		while ( true ) {
			final var position = arguments.get( 1 );
			positions.add( position );
			sqlAppender.append( " when i.idx=" );
			position.accept( walker );
			sqlAppender.append( " then " );
			arguments.get( 2 ).accept( walker );
			array = (Expression) arguments.get( 0 );
			if ( array instanceof SelfRenderingFunctionSqlAstExpression<?> nested
					&& nested.getFunctionRenderer() == this ) {
				arguments = nested.getArguments();
			}
			else {
				break;
			}
		}
		sqlAppender.append( " when i.idx<=cardinality(" );
		array.accept( walker );
		sqlAppender.append( ") then " );
		array.accept( walker );
		sqlAppender.append( "[i.idx] end from system_range(1," );
		sqlAppender.append( Integer.toString( maximumArraySize ) );
		sqlAppender.append( ") i(idx) where i.idx<=greatest(coalesce(cardinality(" );
		array.accept( walker );
		sqlAppender.append( "),0)" );
		for ( var position : positions ) {
			sqlAppender.append( ',' );
			position.accept( walker );
		}
		sqlAppender.append( ") order by i.idx),array[])" );
	}
}
