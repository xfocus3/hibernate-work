package org.hibernate.orm.test.query.hql;

import org.hibernate.dialect.H2Dialect;
import org.hibernate.query.sqm.produce.function.internal.PatternRenderer;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.type.StandardBasicTypes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@RequiresDialect(H2Dialect.class)
@DomainModel
@SessionFactory
@JiraKey("HHH-13846")
class PatternLiteralSqlTest {
	@Test
	void markers() {
		assertEquals( 0, new PatternRenderer( "??" ).getParamCount() );
		assertEquals( 1, new PatternRenderer( "??2?1??" ).getParamCount() );
		assertEquals( 2, new PatternRenderer( "?2?1" ).getParamCount() );
		assertTrue( new PatternRenderer( "f('??',?1,?2...)" ).hasVarargs() );
		assertThrows( IllegalArgumentException.class, () -> new PatternRenderer( "f(?)" ) );
	}

	@Test
	void escapedRegex(SessionFactoryScope scope) {
		var factory = scope.getSessionFactory();
		factory.getQueryEngine().getSqmFunctionRegistry().registerPattern(
				"strip_punctuation", "regexp_replace(?1,'[??@]','')",
				factory.getTypeConfiguration().getBasicTypeRegistry().resolve( StandardBasicTypes.STRING )
		);
		scope.inTransaction( session -> assertEquals( "abc", session.createQuery(
				"select strip_punctuation(:input)", String.class )
				.setParameter( "input", "a?b@c" )
				.getSingleResult() ) );
	}

	@Test
	void escapedDigitsAndReorderedArguments(SessionFactoryScope scope) {
		var factory = scope.getSessionFactory();
		factory.getQueryEngine().getSqmFunctionRegistry().registerPattern(
				"join_values", "concat(?2,'??1',?1,'????')",
				factory.getTypeConfiguration().getBasicTypeRegistry().resolve( StandardBasicTypes.STRING )
		);
		scope.inTransaction( session -> assertEquals( "b?1a??", session.createQuery(
				"select join_values('a','b')", String.class ).getSingleResult() ) );
	}
}
