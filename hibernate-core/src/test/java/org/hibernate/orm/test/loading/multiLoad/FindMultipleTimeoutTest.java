package org.hibernate.orm.test.loading.multiLoad;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import org.hibernate.FindMultipleOption;
import org.hibernate.Session;
import org.hibernate.dialect.H2Dialect;

import org.hibernate.testing.jdbc.JdbcSpies;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@JiraKey("HHH-13773")
@RequiresDialect(H2Dialect.class)
@DomainModel(annotatedClasses = FindMultipleTimeoutTest.Item.class)
@SessionFactory
class FindMultipleTimeoutTest {
	@Test
	void splitLoad(SessionFactoryScope scope) {
		scope.inSession( owner -> owner.doWork( connection -> {
			final List<Integer> timeouts = new ArrayList<>();
			final var context = new JdbcSpies.SpyContext();
			context.registerCallback( (spy, method, args, result) -> {
				if ( spy instanceof PreparedStatement statement && method.getName().equals( "executeQuery" ) ) {
					try {
						timeouts.add( statement.getQueryTimeout() );
					}
					catch (SQLException ex) {
						throw new AssertionError( ex );
					}
				}
			} );
			try ( var session = scope.getSessionFactory().withOptions()
					.connection( JdbcSpies.spy( connection, context ) ).openSession() ) {
				load( session );
				assertThat( timeouts ).as( "default" ).containsExactly( 0, 0, 0 );
				timeouts.clear();

				session.setProperty( "jakarta.persistence.query.timeout", 7000 );
				load( session );
				assertThat( timeouts ).as( "session hint" ).containsExactly( 0, 0, 0 );
				timeouts.clear();

				session.createSelectionQuery( "from TimeoutItem", Item.class ).setTimeout( 9 ).getResultList();
				assertThat( timeouts ).as( "explicit HQL timeout" ).containsExactly( 9 );
				timeouts.clear();

				load( session );
				assertThat( timeouts ).as( "after HQL" ).containsExactly( 0, 0, 0 );
			}
		} ) );
	}

	private static void load(Session session) {
		assertThat( session.findMultiple( Item.class, List.of( 1, 2, 3, 4, 5 ),
				new FindMultipleOption.BatchSize( 2 ) ) ).hasSize( 5 );
	}

	@Entity(name = "TimeoutItem")
	static class Item {
		@Id
		Integer id;
	}
}
