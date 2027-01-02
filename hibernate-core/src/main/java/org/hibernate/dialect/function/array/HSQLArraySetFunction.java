package org.hibernate.dialect.function.array;

import java.util.List;

import org.hibernate.sql.ast.spi.translation.SqlAstTranslator;
import org.hibernate.sql.spi.SqlAppender;
import org.hibernate.sql.ast.spi.SqlAstNode;
import org.hibernate.sql.ast.spi.query.expression.Expression;

/**
 * HSQLDB array_set function.
 */
public class HSQLArraySetFunction extends ArraySetUnnestFunction {

	public HSQLArraySetFunction() {
	}

	@Override
	void renderRange(
			SqlAppender sqlAppender,
			Expression array,
			List<SqlAstNode> positions,
			SqlAstTranslator<?> walker) {
		sqlAppender.append( "unnest(sequence_array(1," );
		renderSize( sqlAppender, array, positions, walker );
		sqlAppender.append( ",1))" );
	}
}
