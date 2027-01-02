package org.hibernate.orm.test.query.hql;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedAttributeNode;
import jakarta.persistence.NamedEntityGraph;

import org.hibernate.Hibernate;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static jakarta.persistence.FetchType.LAZY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

@JiraKey("HHH-11208")
@DomainModel(annotatedClasses = { NamedGraphPlanTest.Item.class, NamedGraphPlanTest.Person.class })
@SessionFactory
class NamedGraphPlanTest {
	private static final String FETCH = "jakarta.persistence.fetchgraph";
	private static final String LOAD = "jakarta.persistence.loadgraph";

	@Test
	void planShapes(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var item = new Item();
			item.id = 1;
			item.owner = new Person();
			item.owner.id = 2;
			item.reviewer = new Person();
			item.reviewer.id = 3;
			session.persist( item.owner );
			session.persist( item.reviewer );
			session.persist( item );
		} );
		final var factory = scope.getSessionFactory();
		final var cache = factory.getQueryEngine().getInterpretationCache();
		final int originalPlans = cache.getNumberOfCachedQueryPlans();
		final int originalHql = cache.getNumberOfCachedHqlInterpretations();
		check( scope, null, null, false, true );
		check( scope, null, null, false, true );
		assertThat( cache.getNumberOfCachedQueryPlans() ).isEqualTo( originalPlans + 1 );
		assertThat( cache.getNumberOfCachedHqlInterpretations() ).isEqualTo( originalHql + 1 );

		final var annotated = factory.findEntityGraphByName( "item.owner" );
		check( scope, annotated, FETCH, true, false );
		assertThat( cache.getNumberOfCachedQueryPlans() ).isEqualTo( originalPlans + 1 );
		final var source = factory.createEntityGraph( Item.class );
		final var nested = source.addSubgraph( "owner" );
		factory.addNamedEntityGraph( "stable.owner", source );
		nested.addAttributeNodes( "id" );
		factory.addNamedEntityGraph( "stable.reviewer", factory.findEntityGraphByName( "item.reviewer" ) );
		final var owner = factory.findEntityGraphByName( "stable.owner" );
		final var reviewer = factory.findEntityGraphByName( "stable.reviewer" );
		assertThat( owner.isMutable() ).isFalse();
		final var registered = owner.getAttributeNode( "owner" ).getSubgraphs().get( Person.class );
		assertThat( registered.getAttributeNodes() ).isEmpty();
		assertThatIllegalStateException()
				.isThrownBy( () -> registered.addAttributeNodes( "id" ) );
		check( scope, owner, FETCH, true, false );
		check( scope, owner, FETCH, true, false );
		check( scope, reviewer, FETCH, false, true );
		// LOAD retains the eager reviewer, FETCH suppresses it even on a plan cache hit.
		check( scope, owner, LOAD, true, true );
		check( scope, owner, LOAD, true, true );
		check( scope, owner, FETCH, true, false );
		final int namedPlans = cache.getNumberOfCachedQueryPlans();

		final var copy = scope.fromTransaction( session -> session.getEntityGraph( "stable.owner" ) );
		assertThat( copy ).isNotSameAs( owner );
		check( scope, copy, FETCH, true, false );
		copy.addAttributeNodes( "reviewer" );
		check( scope, copy, FETCH, true, true );
		check( scope, owner, FETCH, true, false );
		check( scope, null, null, false, true );
		assertThat( cache.getNumberOfCachedHqlInterpretations() ).isEqualTo( originalHql + 1 );
		assertThat( cache.getNumberOfCachedQueryPlans() ).isEqualTo( namedPlans );
		factory.addNamedEntityGraph( "stable.owner", copy );
		final var replaced = factory.findEntityGraphByName( "stable.owner" );
		assertThat( replaced ).isNotSameAs( owner );
		check( scope, replaced, FETCH, true, true );
		check( scope, owner, FETCH, true, false );
		assertThat( namedPlans ).isEqualTo( originalPlans + 4 );
		assertThat( cache.getNumberOfCachedQueryPlans() ).isEqualTo( originalPlans + 5 );
	}

	private static void check(SessionFactoryScope scope, EntityGraph<?> graph, String hint,
			boolean owner, boolean reviewer) {
		scope.inTransaction( session -> {
			final var query = session.createSelectionQuery( "from GraphPlanItem", Item.class );
			if ( graph != null ) {
				query.setHint( hint, graph );
			}
			final var item = query.getSingleResult();
			assertThat( Hibernate.isInitialized( item.owner ) ).isEqualTo( owner );
			assertThat( Hibernate.isInitialized( item.reviewer ) ).isEqualTo( reviewer );
		} );
	}

	@Entity(name = "GraphPlanItem")
	@NamedEntityGraph(name = "item.owner", attributeNodes = @NamedAttributeNode("owner"))
	@NamedEntityGraph(name = "item.reviewer", attributeNodes = @NamedAttributeNode("reviewer"))
	static class Item {
		@Id int id;
		@ManyToOne(fetch = LAZY) Person owner;
		@ManyToOne Person reviewer;
	}

	@Entity(name = "GraphPlanPerson")
	static class Person {
		@Id int id;
	}
}
