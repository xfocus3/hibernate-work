package org.hibernate.orm.test.annotations.derivedidentities;

import java.io.Serializable;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

@JiraKey("HHH-21557")
@DomainModel(annotatedClasses = { NestedUniqueKeyInIdTest.Boss.class, NestedUniqueKeyInIdTest.Worker.class,
		NestedUniqueKeyInIdTest.Shift.class })
@SessionFactory(useCollectingStatementObserver = true)
class NestedUniqueKeyInIdTest {
	@BeforeEach
	void prepare(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			for ( int i = 1; i <= 2; i++ ) {
				final var boss = new Boss();
				boss.id = i;
				boss.code = "B" + i;
				session.persist( boss );
				final var worker = new Worker();
				worker.id = new WorkerId( boss, "W" );
				session.persist( worker );
				final var shift = new Shift();
				shift.id = new ShiftId( worker, 1 );
				session.persist( shift );
			}
		} );
	}

	@AfterEach
	void cleanup(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void fetchBoth(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var observer = scope.getCollectingStatementObserver();
			observer.clear();
			final var shifts = session.createSelectionQuery(
					"from Shift s join fetch s.id.worker w join fetch w.id.boss order by w.id.boss.code",
					Shift.class ).list();
			assertEquals( 2, shifts.size() );
			for ( int i = 0; i < shifts.size(); i++ ) {
				final var shift = shifts.get( i );
				final var worker = shift.id.worker();
				final var boss = worker.id.boss();
				assertEquals( "B" + ( i + 1 ), boss.code );
				assertSame( worker, session.find( Worker.class, new WorkerId( boss, "W" ) ) );
				assertSame( shift, session.find( Shift.class, new ShiftId( worker, 1 ) ) );
			}
			observer.assertQueries().hasSize( 1 );
		} );
	}

	@Test
	void fetchWorker(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertEquals( 2, session.createSelectionQuery(
				"from Shift s join fetch s.id.worker", Shift.class ).list().size() ) );
	}

	@Test
	void plainQuery(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertEquals( 2, session.createSelectionQuery(
				"from Shift", Shift.class ).list().size() ) );
	}

	@Test
	void findById(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var boss = session.find( Boss.class, 1 );
			final var worker = session.find( Worker.class, new WorkerId( boss, "W" ) );
			assertSame( worker, session.find( Shift.class, new ShiftId( worker, 1 ) ).id.worker() );
		} );
	}

	@Entity(name = "Boss")
	static class Boss implements Serializable {
		@Id int id;
		@Column(unique = true) String code;
	}

	@Embeddable
	record WorkerId(@ManyToOne @JoinColumn(name = "boss_code", referencedColumnName = "code") Boss boss,
			String n) implements Serializable {
	}

	@Entity(name = "Worker")
	static class Worker implements Serializable {
		@EmbeddedId WorkerId id;
	}

	@Embeddable
	record ShiftId(@ManyToOne Worker worker, int n) implements Serializable {
	}

	@Entity(name = "Shift")
	static class Shift {
		@EmbeddedId ShiftId id;
	}
}
