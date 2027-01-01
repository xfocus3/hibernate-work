package org.hibernate.test.stat;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.orm.micrometer.HibernateQueryMetrics;
import org.hibernate.stat.internal.StatisticsImpl;
import org.hibernate.stat.spi.StatisticsFactory;
import org.hibernate.stat.spi.StatisticsImplementor;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.Test;

import static org.hibernate.cfg.StatisticsSettings.GENERATE_STATISTICS;
import static org.hibernate.cfg.StatisticsSettings.STATS_BUILDER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Jira("https://hibernate.atlassian.net/browse/HHH-17250")
@ServiceRegistry(settings = {
		@Setting(name = GENERATE_STATISTICS, value = "true"),
		@Setting(name = STATS_BUILDER, value = "org.hibernate.test.stat.QueryMetricsLoadTest$Factory")
})
@DomainModel(annotatedClasses = {Account.class, AccountId.class})
@SessionFactory
public class QueryMetricsLoadTest {
	@Test
	void scanOncePerLoad(SessionFactoryScope scope) {
		final var factory = scope.getSessionFactory();
		final var statistics = (CountingStatistics) factory.getStatistics();
		scope.inTransaction( session -> {
			for ( int i = 1; i <= 8; i++ ) {
				session.persist( new Account( new AccountId( i ), "account" + i ) );
			}
		} );
		final var registry = new CompositeMeterRegistry();
		final var first = new SimpleMeterRegistry();
		final var second = new SimpleMeterRegistry();
		try {
			registry.add( first );
			registry.add( second );
			HibernateQueryMetrics.monitor( registry, factory, "accounts" );
			statistics.queryExecuted( "existing", 2, 1 );
			statistics.scans = 0;
			loadAccounts( scope );
			final int scansForFirstLoad = statistics.scans;
			assertEquals( 2, rows( first, "existing" ) );
			statistics.queryExecuted( "existing", 3, 1 );
			assertEquals( 5, rows( first, "existing" ) );
			statistics.queryExecuted( "additional", 7, 1 );
			loadAccounts( scope );
			assertEquals( 7, rows( first, "additional" ) );
			assertEquals( 7, rows( second, "additional" ) );
			assertEquals( 1, scansForFirstLoad );
			assertEquals( 2, statistics.scans );
			scope.inTransaction( session -> {
				try ( var cursor = session.createSelectionQuery( "from Account", Account.class ).scroll() ) {
					assertTrue( cursor.next() );
					statistics.queryExecuted( "between rows", 11, 1 );
					assertTrue( cursor.next() );
					assertEquals( 11, rows( first, "between rows" ) );
					statistics.queryPlanCacheMiss( "plan only" );
					assertTrue( cursor.next() );
					assertEquals( 0, rows( first, "plan only" ) );

					// Clearing and refilling the statistics may leave the execution count unchanged.
					final long count = statistics.getQueryExecutionCount() + statistics.getQueryCacheHitCount();
					statistics.clear();
					for ( long i = 1; i < count; i++ ) {
						statistics.queryExecuted( "refill", 1, 1 );
					}
					statistics.queryExecuted( "after clear", 13, 1 );
					assertEquals( count, statistics.getQueryExecutionCount() + statistics.getQueryCacheHitCount() );
					assertTrue( cursor.next() );
					assertEquals( 13, rows( first, "after clear" ) );
				}
			} );
		}
		finally {
			registry.close();
			first.close();
			second.close();
		}
	}

	private static void loadAccounts(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var accounts = session.createSelectionQuery( "from Account", Account.class ).getResultList();
			assertEquals( 8, accounts.size() );
		} );
	}

	private static double rows(MeterRegistry registry, String key) {
		return registry.get( "hibernate.query.execution.rows" ).tags( "query", key ).functionCounter().count();
	}

	public static class Factory implements StatisticsFactory {
		@Override
		public StatisticsImplementor buildStatistics(SessionFactoryImplementor factory) {
			return new CountingStatistics( factory );
		}
	}

	private static class CountingStatistics extends StatisticsImpl {
		int scans;

		CountingStatistics(SessionFactoryImplementor factory) {
			super( factory );
		}

		@Override
		public String[] getQueries() {
			scans++;
			return super.getQueries();
		}
	}
}
