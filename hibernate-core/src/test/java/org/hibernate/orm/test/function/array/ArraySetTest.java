package org.hibernate.orm.test.function.array;

import java.util.Collection;
import java.util.List;

import org.hibernate.query.SemanticException;
import org.hibernate.query.criteria.JpaCriteriaQuery;
import org.hibernate.query.criteria.JpaRoot;
import org.hibernate.query.sqm.spi.NodeBuilder;

import org.hibernate.testing.jdbc.SharedDriverManagerTypeCacheClearingIntegrator;
import org.hibernate.testing.orm.junit.BootstrapServiceRegistry;
import org.hibernate.testing.orm.junit.DialectFeatureChecks;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.RequiresDialectFeature;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Tuple;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Christian Beikov
 */
@DomainModel(annotatedClasses = EntityWithArrays.class)
@SessionFactory
@RequiresDialectFeature( feature = DialectFeatureChecks.SupportsStructuralArrays.class)
@RequiresDialectFeature(feature = DialectFeatureChecks.SupportsArraySet.class)
// Clear the type cache, otherwise we might run into ORA-21700: object does not exist or is marked for delete
@BootstrapServiceRegistry(integrators = SharedDriverManagerTypeCacheClearingIntegrator.class)
public class ArraySetTest {

	@BeforeEach
	public void prepareData(SessionFactoryScope scope) {
		scope.inTransaction( em -> {
			em.persist( new EntityWithArrays( 1L, new String[]{} ) );
			em.persist( new EntityWithArrays( 2L, new String[]{ "abc", null, "def" } ) );
			em.persist( new EntityWithArrays( 3L, null ) );
		} );
	}

	@AfterEach
	public void cleanup(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	public void testReadBrackets(SessionFactoryScope scope) {
		checkReads( scope, "e.theArray[3], e.theArray[1]" );
	}

	@Test
	public void testReadFunctions(SessionFactoryScope scope) {
		checkReads( scope, "array_get(e.theArray, 3), array_get(e.theArray, 1)" );
	}

	private void checkReads(SessionFactoryScope scope, String expressions) {
		scope.inSession( session -> {
			final var result = session.createSelectionQuery(
					"select " + expressions + " from EntityWithArrays e where e.id = 2", Tuple.class )
					.getSingleResult();
			assertEquals( "def", result.get( 0 ) );
			assertEquals( "abc", result.get( 1 ) );
		} );
	}

	@Test
	public void testReadNested(SessionFactoryScope scope) {
		scope.inSession( session -> {
			final var result = session.createSelectionQuery( """
					select array_set(array_set(e.theArray, 1, e.theArray[3]), 3, e.theArray[1])
					from EntityWithArrays e where e.id = 2
					""", String[].class ).getSingleResult();
			assertArrayEquals( new String[] { "def", null, "abc" }, result );
		} );
	}

	@Test
	public void testReadConstructed(SessionFactoryScope scope) {
		scope.inSession( session -> {
			final var result = session.createSelectionQuery( """
					select [e.theArray[3], e.theArray[1]] from EntityWithArrays e where e.id = 2
					""", String[].class ).getSingleResult();
			assertArrayEquals( new String[] { "def", "abc" }, result );
		} );
	}

	@Test
	public void testExplicitArrayUpdate(SessionFactoryScope scope) {
		checkArrayUpdate( scope, "e.theArray = array_set(array_set(e.theArray, 1, :first), :position, 'two'), e.theLabel = A" );
	}

	@Test
	@JiraKey("HHH-18082")
	public void testIndexedArrayUpdate(SessionFactoryScope scope) {
		checkArrayUpdate( scope, "e.theArray[1] = :first, e.theLabel = A, e.theArray[:position] = 'two'" );
	}

	@Test
	@JiraKey("HHH-18082")
	public void testIndexedSwap(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			assertEquals( 1, session.createMutationQuery( """
					update EntityWithArrays e set e.theArray[1] = e.theArray[3], e.theArray[3] = e.theArray[1]
					where e.id = 2
					""" ).executeUpdate() );
		} );
		scope.inTransaction( session -> assertArrayEquals( new String[] { "def", null, "abc" },
				session.find( EntityWithArrays.class, 2L ).getTheArray() ) );
	}

	@Test
	@JiraKey("HHH-18082")
	public void testIndexedReadParameters(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			assertEquals( 1, session.createMutationQuery( """
					update EntityWithArrays e set e.theArray[1] = e.theArray[:source], e.theArray[3] = e.theArray[:missing]
					where e.id = 2
					""" ).setParameter( "source", 3 ).setParameter( "missing", 100 ).executeUpdate() );
		} );
		scope.inTransaction( session -> assertArrayEquals( new String[] { "def", null, null },
				session.find( EntityWithArrays.class, 2L ).getTheArray() ) );
	}

	@Test
	@JiraKey("HHH-18082")
	public void testIndexedSingle(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			assertEquals( 1, session.createMutationQuery(
					"update EntityWithArrays e set e.theArray[3] = 'end' where e.id = 3" ).executeUpdate() );
		} );
		scope.inTransaction( session -> assertArrayEquals( new String[] { null, null, "end" },
				session.find( EntityWithArrays.class, 3L ).getTheArray() ) );
	}

	@Test
	@JiraKey("HHH-18082")
	public void testIndexedInvalidTargets(SessionFactoryScope scope) {
		scope.inSession( session -> {
			for ( String assignment : List.of(
					"e.id[1] = 1",
					"e.theArray[1] = 'a', e.theArray = null",
					"e.theArray = null, e.theArray[1] = 'a'" ) ) {
				final var error = assertThrows( SemanticException.class,
						() -> session.createMutationQuery( "update EntityWithArrays e set " + assignment ) );
				assertTrue( error.getMessage().contains( assignment.startsWith( "e.id" )
						? "Indexed assignment requires a basic array"
						: "Cannot assign both an array and its elements" ) );
			}
		} );
	}

	@Test
	@JiraKey("HHH-18082")
	public void testIndexedConflict(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.createMutationQuery( """
				insert into EntityWithArrays (id) values (2L)
				on conflict (id) do update set theArray[1] = 'first', theArray[2] = 'second'
				""" ).executeUpdate() );
		scope.inTransaction( session -> assertArrayEquals( new String[] { "first", "second", "def" },
				session.find( EntityWithArrays.class, 2L ).getTheArray() ) );
	}

	private void checkArrayUpdate(SessionFactoryScope scope, String assignments) {
		scope.inTransaction( session -> {
			final int updated = session.createMutationQuery( "update EntityWithArrays e set " + assignments )
					.setParameter( "first", "one" )
					.setParameter( "position", 2 )
					.executeUpdate();
			assertEquals( 3, updated );
		} );
		scope.inTransaction( session -> {
			final var rows = session.createSelectionQuery(
					"select e.theArray, e.theLabel from EntityWithArrays e order by e.id", Tuple.class )
					.getResultList();
			assertEquals( 3, rows.size() );
			assertArrayEquals( new String[] { "one", "two" }, rows.get( 0 ).get( 0, String[].class ) );
			assertArrayEquals( new String[] { "one", "two", "def" }, rows.get( 1 ).get( 0, String[].class ) );
			assertArrayEquals( new String[] { "one", "two" }, rows.get( 2 ).get( 0, String[].class ) );
			for ( var row : rows ) {
				assertEquals( Label.A, row.get( 1 ) );
			}
		} );
	}

	@Test
	public void testSet(SessionFactoryScope scope) {
		scope.inSession( em -> {
			//tag::hql-array-set-example[]
			List<Tuple> results = em.createQuery( "select e.id, array_set(e.theArray, 1, 'xyz') from EntityWithArrays e order by e.id", Tuple.class )
					.getResultList();
			//end::hql-array-set-example[]
			assertEquals( 3, results.size() );
			assertEquals( 1L, results.get( 0 ).get( 0 ) );
			assertArrayEquals( new String[] { "xyz" }, results.get( 0 ).get( 1, String[].class ) );
			assertEquals( 2L, results.get( 1 ).get( 0 ) );
			assertArrayEquals( new String[] { "xyz", null, "def" }, results.get( 1 ).get( 1, String[].class ) );
			assertEquals( 3L, results.get( 2 ).get( 0 ) );
			assertArrayEquals( new String[] { "xyz" }, results.get( 2 ).get( 1, String[].class ) );
		} );
	}

	@Test
	public void testSetNullElement(SessionFactoryScope scope) {
		scope.inSession( em -> {
			List<Tuple> results = em.createQuery( "select e.id, array_set(e.theArray, 1, null) from EntityWithArrays e order by e.id", Tuple.class )
					.getResultList();
			assertEquals( 3, results.size() );
			assertEquals( 1L, results.get( 0 ).get( 0 ) );
			assertArrayEquals( new String[] { null }, results.get( 0 ).get( 1, String[].class ) );
			assertEquals( 2L, results.get( 1 ).get( 0 ) );
			assertArrayEquals( new String[] { null, null, "def" }, results.get( 1 ).get( 1, String[].class ) );
			assertEquals( 3L, results.get( 2 ).get( 0 ) );
			assertArrayEquals( new String[] { null }, results.get( 2 ).get( 1, String[].class ) );
		} );
	}

	@Test
	public void testSetFillNulls(SessionFactoryScope scope) {
		scope.inSession( em -> {
			List<Tuple> results = em.createQuery( "select e.id, array_set(e.theArray, 3, 'aaa') from EntityWithArrays e order by e.id", Tuple.class )
					.getResultList();
			assertEquals( 3, results.size() );
			assertEquals( 1L, results.get( 0 ).get( 0 ) );
			assertArrayEquals( new String[] { null, null, "aaa" }, results.get( 0 ).get( 1, String[].class ) );
			assertEquals( 2L, results.get( 1 ).get( 0 ) );
			assertArrayEquals( new String[] { "abc", null, "aaa" }, results.get( 1 ).get( 1, String[].class ) );
			assertEquals( 3L, results.get( 2 ).get( 0 ) );
			assertArrayEquals( new String[] { null, null, "aaa" }, results.get( 2 ).get( 1, String[].class ) );
		} );
	}

	@Test
	public void testNodeBuilderArray(SessionFactoryScope scope) {
		scope.inSession( em -> {
			final NodeBuilder cb = (NodeBuilder) em.getCriteriaBuilder();
			final JpaCriteriaQuery<Tuple> cq = cb.createTupleQuery();
			final JpaRoot<EntityWithArrays> root = cq.from( EntityWithArrays.class );
			cq.multiselect(
					root.get( "id" ),
					cb.arraySet( root.<String[]>get( "theArray" ), cb.literal( 1 ), cb.literal( "xyz" ) ),
					cb.arraySet( root.get( "theArray" ), cb.literal( 1 ), "xyz" ),
					cb.arraySet( root.<String[]>get( "theArray" ), 1, cb.literal( "xyz" ) ),
					cb.arraySet( root.get( "theArray" ), 1, "xyz" )
			);
			em.createQuery( cq ).getResultList();

			// Should all fail to compile
//			cb.arraySet( root.<Integer[]>get( "theArray" ), cb.literal( 1 ), cb.literal( "xyz" ) );
//			cb.arraySet( root.<Integer[]>get( "theArray" ), cb.literal( 1 ), "xyz" );
//			cb.arraySet( root.<Integer[]>get( "theArray" ), 1, cb.literal( "xyz" ) );
//			cb.arraySet( root.<Integer[]>get( "theArray" ), 1, "xyz" );
		} );
	}

	@Test
	public void testNodeBuilderCollection(SessionFactoryScope scope) {
		scope.inSession( em -> {
			final NodeBuilder cb = (NodeBuilder) em.getCriteriaBuilder();
			final JpaCriteriaQuery<Tuple> cq = cb.createTupleQuery();
			final JpaRoot<EntityWithArrays> root = cq.from( EntityWithArrays.class );
			cq.multiselect(
					root.get( "id" ),
					cb.collectionSet( root.<Collection<String>>get( "theCollection" ), cb.literal( 1 ), cb.literal( "xyz" ) ),
					cb.collectionSet( root.get( "theCollection" ), cb.literal( 1 ), "xyz" ),
					cb.collectionSet( root.<Collection<String>>get( "theCollection" ), 1, cb.literal( "xyz" ) ),
					cb.collectionSet( root.get( "theCollection" ), 1, "xyz" )
			);
			em.createQuery( cq ).getResultList();

			// Should all fail to compile
//			cb.collectionSet( root.<Collection<Integer>>get( "theCollection" ), cb.literal( 1 ), cb.literal( "xyz" ) );
//			cb.collectionSet( root.<Collection<Integer>>get( "theCollection" ), cb.literal( 1 ), "xyz" );
//			cb.collectionSet( root.<Collection<Integer>>get( "theCollection" ), 1, cb.literal( "xyz" ) );
//			cb.collectionSet( root.<Collection<Integer>>get( "theCollection" ), 1, "xyz" );
		} );
	}

}
