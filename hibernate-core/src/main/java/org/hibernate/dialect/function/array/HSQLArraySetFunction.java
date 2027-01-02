package org.hibernate.dialect.function.array;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.metamodel.model.domain.ReturnableType;
import org.hibernate.sql.ast.spi.translation.SqlAstTranslator;
import org.hibernate.sql.spi.SqlAppender;
import org.hibernate.sql.ast.spi.SqlAstNode;

/**
 * HSQLDB array_set function.
 */
public class HSQLArraySetFunction extends ArraySetUnnestFunction {

	public HSQLArraySetFunction() {
	}

	@Override
	public void render(
			SqlAppender sqlAppender,
			List<? extends SqlAstNode> sqlAstArguments,
			ReturnableType<?> returnType,
			SqlAstTranslator<?> walker) {
		// HSQLDB rejects a reference to the outer array in an aggregate expression.
		final var positions = new ArrayList<SqlAstNode>();
		sqlAppender.append( "array(select case" );
		final var array = renderAssignments( sqlAppender, sqlAstArguments, positions, walker );
		sqlAppender.append( " else t.val end from unnest(sequence_array(1," );
		renderSize( sqlAppender, array, positions, walker );
		sqlAppender.append( ",1)) i(idx) left join unnest(" );
		array.accept( walker );
		sqlAppender.append( ") with ordinality t(val, idx) on i.idx=t.idx order by i.idx)" );
	}
}
