package org.hibernate.dialect.function.array;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.metamodel.model.domain.ReturnableType;
import org.hibernate.sql.ast.spi.translation.SqlAstTranslator;
import org.hibernate.sql.spi.SqlAppender;
import org.hibernate.sql.ast.spi.SqlAstNode;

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
		final var positions = new ArrayList<SqlAstNode>();
		// Like array_agg, return null if the range has no rows.
		sqlAppender.append( "nullif(array(select case" );
		final var array = renderAssignments( sqlAppender, sqlAstArguments, positions, walker );
		sqlAppender.append( " when i.idx<=cardinality(" );
		array.accept( walker );
		sqlAppender.append( ") then " );
		array.accept( walker );
		sqlAppender.append( "[i.idx] end from system_range(1," );
		sqlAppender.append( Integer.toString( maximumArraySize ) );
		sqlAppender.append( ") i(idx) where i.idx<=" );
		renderSize( sqlAppender, array, positions, walker );
		sqlAppender.append( " order by i.idx),array[])" );
	}
}
