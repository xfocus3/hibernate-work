package org.hibernate.orm.test.filter;

import org.hibernate.annotations.SQLRestriction;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

@JiraKey("HHH-21566")
@DomainModel(annotatedClasses = { RestrictedCaseAggregateTest.Payment.class, RestrictedCaseAggregateTest.Account.class })
@SessionFactory
class RestrictedCaseAggregateTest {
	@AfterEach
	void cleanup(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void reportedTotals(SessionFactoryScope scope) {
		prepare( scope, false );
		check( scope, "p.account", "", 70, 20 );
	}

	@Test
	void hiddenTarget(SessionFactoryScope scope) {
		prepare( scope, true );
		check( scope, "p.account", "", 100, 20 );
	}

	@Test
	void explicitLeftJoin(SessionFactoryScope scope) {
		prepare( scope, true );
		check( scope, "a", "left join p.account a", 100, 20 );
	}

	@Test
	void foreignKey(SessionFactoryScope scope) {
		prepare( scope, true );
		check( scope, "fk(p.account)", "", 100, 50 );
	}

	private void check(SessionFactoryScope scope, String expression, String join, long total, long subtotal) {
		scope.inSession( session -> {
			final var result = session.createSelectionQuery( """
					select sum(p.amount), sum(case when %s is not null then p.amount else 0 end)
					from Payment p %s
					""".formatted( expression, join ), Object[].class ).getSingleResult();
			assertArrayEquals( new Object[] { total, subtotal }, result );
		} );
	}

	private void prepare(SessionFactoryScope scope, boolean withHidden) {
		scope.inTransaction( session -> {
			final var visible = new Account( 1, "STANDARD" );
			session.persist( visible );
			session.persist( new Payment( 1, 50, null ) );
			session.persist( new Payment( 2, 20, visible ) );
			if ( withHidden ) {
				final var hidden = new Account( 2, "OTHER" );
				session.persist( hidden );
				session.persist( new Payment( 3, 30, hidden ) );
			}
		} );
	}

	@Entity(name = "Account")
	@SQLRestriction("kind = 'STANDARD'")
	static class Account {
		@Id
		int id;
		String kind;

		Account() {
		}

		Account(int id, String kind) {
			this.id = id;
			this.kind = kind;
		}
	}

	@Entity(name = "Payment")
	static class Payment {
		@Id
		int id;
		int amount;
		@ManyToOne(fetch = FetchType.LAZY)
		Account account;

		Payment() {
		}

		Payment(int id, int amount, Account account) {
			this.id = id;
			this.amount = amount;
			this.account = account;
		}
	}
}
