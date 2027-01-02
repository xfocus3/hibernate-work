package org.hibernate.dialect.function.array;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.metamodel.model.domain.ReturnableType;
import org.hibernate.query.sqm.function.AbstractSqmSelfRenderingFunctionDescriptor;
import org.hibernate.query.sqm.function.SelfRenderingFunctionSqlAstExpression;
import org.hibernate.query.sqm.produce.function.ArgumentTypesValidator;
import org.hibernate.query.sqm.produce.function.StandardArgumentsValidators;
import org.hibernate.query.sqm.produce.function.StandardFunctionArgumentTypeResolvers;
import org.hibernate.sql.ast.spi.translation.SqlAstTranslator;
import org.hibernate.sql.spi.SqlAppender;
import org.hibernate.sql.ast.spi.SqlAstNode;
import org.hibernate.sql.ast.spi.query.expression.Expression;

import static org.hibernate.query.sqm.produce.function.FunctionParameterType.ANY;
import static org.hibernate.query.sqm.produce.function.FunctionParameterType.INTEGER;

/**
 * Implement the array set function by using {@code unnest}.
 */
public class ArraySetUnnestFunction extends AbstractSqmSelfRenderingFunctionDescriptor {

	public ArraySetUnnestFunction() {
		super(
				"array_set",
				StandardArgumentsValidators.composite(
						new ArrayAndElementArgumentValidator( 0, 2 ),
						new ArgumentTypesValidator( null, ANY, INTEGER, ANY )
				),
				ArrayViaArgumentReturnTypeResolver.DEFAULT_INSTANCE,
				StandardFunctionArgumentTypeResolvers.composite(
						StandardFunctionArgumentTypeResolvers.IMPLIED_RESULT_TYPE,
						StandardFunctionArgumentTypeResolvers.invariant( ANY, INTEGER, ANY ),
						new ArrayAndElementArgumentTypeResolver( 0, 2 )
				)
		);
	}

	@Override
	public void render(
			SqlAppender sqlAppender,
			List<? extends SqlAstNode> sqlAstArguments,
			ReturnableType<?> returnType,
			SqlAstTranslator<?> walker) {
		final var positions = new ArrayList<SqlAstNode>();
		sqlAppender.append( "(select array_agg(case" );
		final var array = renderAssignments( sqlAppender, sqlAstArguments, positions, walker );
		sqlAppender.append( " else t.val end order by i.idx) from " );
		renderRange( sqlAppender, array, positions, walker );
		sqlAppender.append( " i(idx) left join unnest(" );
		array.accept( walker );
		sqlAppender.append( ") with ordinality t(val, idx) on i.idx=t.idx)" );
	}

	void renderRange(
			SqlAppender sqlAppender,
			Expression array,
			List<SqlAstNode> positions,
			SqlAstTranslator<?> walker) {
		sqlAppender.append( "generate_series(1," );
		renderSize( sqlAppender, array, positions, walker );
		sqlAppender.append( ')' );
	}

	// Render the original array only, not a nested subquery for every occurrence of its input.
	// Checking the outermost call first lets the last assignment win for a repeated position.
	final Expression renderAssignments(
			SqlAppender sqlAppender,
			List<? extends SqlAstNode> arguments,
			List<SqlAstNode> positions,
			SqlAstTranslator<?> walker) {
		while ( true ) {
			final var position = arguments.get( 1 );
			positions.add( position );
			sqlAppender.append( " when i.idx=" );
			position.accept( walker );
			sqlAppender.append( " then " );
			arguments.get( 2 ).accept( walker );
			final var array = (Expression) arguments.get( 0 );
			if ( array instanceof SelfRenderingFunctionSqlAstExpression<?> nested
					&& nested.getFunctionRenderer() == this ) {
				arguments = nested.getArguments();
			}
			else {
				return array;
			}
		}
	}

	static void renderSize(
			SqlAppender sqlAppender,
			Expression array,
			List<SqlAstNode> positions,
			SqlAstTranslator<?> walker) {
		sqlAppender.append( "greatest(coalesce(cardinality(" );
		array.accept( walker );
		sqlAppender.append( "),0)" );
		for ( var position : positions ) {
			sqlAppender.append( ',' );
			position.accept( walker );
		}
		sqlAppender.append( ')' );
	}
}
