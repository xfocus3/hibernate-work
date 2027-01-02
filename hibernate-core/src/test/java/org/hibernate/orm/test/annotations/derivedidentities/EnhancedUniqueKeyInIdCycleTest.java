package org.hibernate.orm.test.annotations.derivedidentities;

import java.io.Serializable;

import org.hibernate.Hibernate;
import org.hibernate.testing.bytecode.enhancement.extension.BytecodeEnhanced;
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
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@JiraKey("HHH-21558")
@DomainModel(annotatedClasses = { EnhancedUniqueKeyInIdCycleTest.Boss.class,
		EnhancedUniqueKeyInIdCycleTest.Worker.class, EnhancedUniqueKeyInIdCycleTest.Dept.class })
@SessionFactory
@BytecodeEnhanced
class EnhancedUniqueKeyInIdCycleTest {
	@BeforeEach
	void prepare(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var boss = new Boss();
			boss.id = 1;
			boss.code = "B";
			session.persist( boss );
			final var worker = new Worker();
			worker.id = new WorkerId( boss, "W" );
			session.persist( worker );
			session.flush();
			boss.favorite = worker;
			final var dept = new Dept();
			dept.id = 1;
			dept.head = boss;
			session.persist( dept );
			final var other = new Boss();
			other.id = 2;
			other.code = "C";
			session.persist( other );
		} );
	}

	@AfterEach
	void cleanup(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	void lazyHead(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var boss = session.find( Dept.class, 1 ).head;
			assertFalse( Hibernate.isInitialized( boss ) );
			checkCycle( boss );
		} );
	}

	@Test
	void referenceThenFind(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var reference = session.getReference( Boss.class, 1 );
			assertFalse( Hibernate.isInitialized( reference ) );
			assertSame( reference, session.find( Boss.class, 1 ) );
			checkCycle( reference );
		} );
	}

	@Test
	void workerAfterDepartment(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var boss = session.find( Dept.class, 1 ).head;
			assertFalse( Hibernate.isInitialized( boss ) );
			final var worker = session.createSelectionQuery( "from Worker", Worker.class ).getSingleResult();
			assertSame( boss, worker.id.boss() );
			assertSame( worker, boss.favorite );
			checkCycle( boss );
		} );
	}

	@Test
	void directFind(SessionFactoryScope scope) {
		scope.inTransaction( session -> checkCycle( session.find( Boss.class, 1 ) ) );
	}

	@Test
	void noCycle(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var other = session.getReference( Boss.class, 2 );
			assertFalse( Hibernate.isInitialized( other ) );
			assertEquals( "C", other.code );
			assertNull( other.favorite );
		} );
	}

	private void checkCycle(Boss boss) {
		assertEquals( "B", boss.code );
		assertEquals( "W", boss.favorite.id.n() );
		assertSame( boss, boss.favorite.id.boss() );
	}

	@Entity(name = "Boss")
	static class Boss implements Serializable {
		@Id int id;
		@Column(unique = true) String code;
		@ManyToOne
		@JoinColumn(name = "fav_boss", referencedColumnName = "boss_code")
		@JoinColumn(name = "fav_n", referencedColumnName = "n")
		Worker favorite;
	}

	@Embeddable
	record WorkerId(@ManyToOne @JoinColumn(name = "boss_code", referencedColumnName = "code") Boss boss,
			@Column(name = "n") String n) implements Serializable {
	}

	@Entity(name = "Worker")
	static class Worker implements Serializable {
		@EmbeddedId WorkerId id;
	}

	@Entity(name = "Dept")
	static class Dept {
		@Id int id;
		@ManyToOne(fetch = FetchType.LAZY) Boss head;
	}
}
