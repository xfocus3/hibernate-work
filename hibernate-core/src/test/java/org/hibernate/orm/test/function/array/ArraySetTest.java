package org.hibernate.orm.test.function.array;

import java.util.Collection;
import java.util.List;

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

/**
 * @author Christian Beikov
 */
@DomainModel(annotatedClasses = EntityWithArrays.class)
@SessionFactory(useCollectingStatementObserver = true)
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
	public void testRhsArrayGetSwap(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final int updated = session.createMutationQuery( """
					update EntityWithArrays e set e.theArray =
					    array_set(array_set(e.theArray, 1, array_get(e.theArray, 3)), 3, array_get(e.theArray, 1))
					where e.id = 2
					""" ).executeUpdate();
			assertEquals( 1, updated );
		} );
		scope.inTransaction( session -> assertArrayEquals( new String[] { "def", null, "abc" },
				session.find( EntityWithArrays.class, 2L ).getTheArray() ) );
	}

	@Test
	public void testRhsSingle(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final int updated = session.createMutationQuery( """
					update EntityWithArrays e set e.theArray = array_set(e.theArray, 1, e.theArray[3])
					where e.id = 2
					""" ).executeUpdate();
			assertEquals( 1, updated );
		} );
		scope.inTransaction( session -> assertArrayEquals( new String[] { "def", null, "def" },
				session.find( EntityWithArrays.class, 2L ).getTheArray() ) );
	}

	@Test
	public void testRhsSelect(SessionFactoryScope scope) {
		scope.inSession( session -> {
			final var result = session.createSelectionQuery( """
					select array_set(array_set(e.theArray, 1, e.theArray[3]), 3, e.theArray[1])
					from EntityWithArrays e where e.id = 2
					""", String[].class ).getSingleResult();
			assertArrayEquals( new String[] { "def", null, "abc" }, result );
		} );
	}

	@Test
	public void testSimultaneousSwap(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final int updated = session.createMutationQuery( """
					update EntityWithArrays e set e.theArray =
					    array_set(array_set(e.theArray, 1, e.theArray[3]), 3, e.theArray[1])
					where e.id = 2
					""" ).executeUpdate();
			assertEquals( 1, updated );
		} );
		scope.inTransaction( session -> assertArrayEquals( new String[] { "def", null, "abc" },
				session.find( EntityWithArrays.class, 2L ).getTheArray() ) );
	}

	@Test
	public void testSimultaneousPositions(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final int updated = session.createMutationQuery( """
					update EntityWithArrays e set e.theArray =
					    array_set(array_set(e.theArray, array_length(e.theArray), :last), 1, :first)
					where e.id = 2
					""" )
					.setParameter( "last", "end" )
					.setParameter( "first", "begin" )
					.executeUpdate();
			assertEquals( 1, updated );
		} );
		scope.inTransaction( session -> assertArrayEquals( new String[] { "begin", null, "end" },
				session.find( EntityWithArrays.class, 2L ).getTheArray() ) );
	}

	@Test
	public void testBoundaryZero(SessionFactoryScope scope) {
		checkBoundary( scope, 0 );
	}

	@Test
	public void testBoundaryNegative(SessionFactoryScope scope) {
		checkBoundary( scope, -1 );
	}

	@Test
	public void testBoundaryNull(SessionFactoryScope scope) {
		checkBoundary( scope, null );
	}

	@Test
	public void testBoundaryPositive(SessionFactoryScope scope) {
		checkBoundary( scope, 4 );
	}

	private void checkBoundary(SessionFactoryScope scope, Integer index) {
		scope.inTransaction( session -> {
			final var expected = session.createNativeQuery( """
					select cardinality((select array_agg(case when i.idx=cast(:pos as integer) then 'x'
					    when the_array is not null and i.idx<=cardinality(the_array) then the_array[i.idx] end)
					    from system_range(1,1000) i(idx) where i.idx<=greatest(case when the_array is not null
					    then cardinality(the_array) else 0 end,cast(:pos as integer))))
					from EntityWithArrays order by id
					""", Integer.class )
					.setParameter( "pos", index, Integer.class )
					.getResultList();
			final var actual = session.createQuery( """
					select array_length(array_set(e.theArray, :pos, 'x')) from EntityWithArrays e order by e.id
					""", Integer.class )
					.setParameter( "pos", index, Integer.class )
					.getResultList();
			assertEquals( 3, expected.size() );
			assertEquals( expected, actual );
		} );
	}

	@Test
	public void testGroupedShape(SessionFactoryScope scope) {
		final var observer = scope.getCollectingStatementObserver();
		observer.clear();
		scope.inTransaction( session -> {
			final int updated = session.createMutationQuery( """
					update EntityWithArrays e set e.theArray =
					    array_set(array_set(array_set(e.theArray, 4, :tail), :position, 'a'), 1, :last)
					""" )
					.setParameter( "tail", "end" )
					.setParameter( "position", 1 )
					.setParameter( "last", "z" )
					.executeUpdate();
			assertEquals( 3, updated );
		} );
		final var sql = observer.getSqlQueries().get( 0 );
		scope.inTransaction( session -> {
			final String[] sparse = { "z", null, null, "end" };
			assertArrayEquals( sparse, session.find( EntityWithArrays.class, 1L ).getTheArray() );
			assertArrayEquals( new String[] { "z", null, "def", "end" }, session.find( EntityWithArrays.class, 2L ).getTheArray() );
			assertArrayEquals( sparse, session.find( EntityWithArrays.class, 3L ).getTheArray() );
		} );
		assertEquals( 1, sql.split( "system_range", -1 ).length - 1 );
	}

	@Test
	public void testGroupedNull(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final int updated = session.createMutationQuery( """
					update EntityWithArrays e set e.theArray =
					    array_set(array_set(e.theArray, :position, :first), 2, null)
					""" )
					.setParameter( "position", 1 )
					.setParameter( "first", "x" )
					.executeUpdate();
			assertEquals( 3, updated );
		} );
		scope.inTransaction( session -> {
			final String[] pair = { "x", null };
			assertArrayEquals( pair, session.find( EntityWithArrays.class, 1L ).getTheArray() );
			assertArrayEquals( new String[] { "x", null, "def" }, session.find( EntityWithArrays.class, 2L ).getTheArray() );
			assertArrayEquals( pair, session.find( EntityWithArrays.class, 3L ).getTheArray() );
		} );
	}

	@Test
	public void testGroupedIntegers(SessionFactoryScope scope) {
		scope.inSession( session -> {
			final var values = session.createSelectionQuery(
					"select array_set(array_set([1, 2, 3], 1, 42), 5, 7)", Integer[].class )
					.getSingleResult();
			assertArrayEquals( new Integer[] { 42, 2, 3, null, 7 }, values );
		} );
	}

	@Test
	public void testIsolateRange(SessionFactoryScope scope) {
		checkNative( scope, "the_array = (select array_agg(case i.idx when 1 then 'one' when 2 then 'two' else 'def' end order by i.idx) from system_range(1,3) i(idx))", "two" );
	}

	@Test
	public void testIsolateCardinality(SessionFactoryScope scope) {
		checkNative( scope, "the_array = (select array_agg(case i.idx when 1 then 'one' when 2 then 'two' else 'def' end order by i.idx) from system_range(1,5) i(idx) where i.idx <= cardinality(the_array))", "two" );
	}

	@Test
	public void testIsolateColumn(SessionFactoryScope scope) {
		checkNative( scope, "the_array = (select array_agg(case i.idx when 1 then 'one' when 2 then 'two' else the_array[i.idx] end order by i.idx) from system_range(1,3) i(idx))", "two" );
	}

	@Test
	public void testIsolateQualifiedColumn(SessionFactoryScope scope) {
		checkNative( scope, "the_array = (select array_agg(case i.idx when 1 then 'one' when 2 then 'two' else EntityWithArrays.the_array[i.idx] end order by i.idx) from system_range(1,3) i(idx))", "two" );
	}

	@Test
	public void testIsolateConstructor(SessionFactoryScope scope) {
		checkNative( scope, "the_array = array(select case i.idx when 1 then 'one' when 2 then 'two' else the_array[i.idx] end from system_range(1,3) i(idx) order by i.idx)", "two" );
	}

	@Test
	public void testIsolateBoundConstructor(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final int updated = session.createNativeMutationQuery( """
					update EntityWithArrays set the_array = array(
					    select case when i.idx = cast(:position as integer) then cast(:second as varchar)
					                when i.idx = 1 then cast(:first as varchar)
					                when i.idx <= cardinality(the_array) then the_array[i.idx]
					           end
					    from system_range(1, 1000) i(idx)
					    where i.idx <= greatest(coalesce(cardinality(the_array), 0), 1, cast(:position as integer))
					    order by i.idx
					)
					""" )
					.setParameter( "position", 4 )
					.setParameter( "first", "one" )
					.setParameter( "second", "two" )
					.executeUpdate();
			assertEquals( 3, updated );
		} );
		scope.inTransaction( session -> {
			final String[] sparse = { "one", null, null, "two" };
			assertArrayEquals( sparse, session.find( EntityWithArrays.class, 1L ).getTheArray() );
			assertArrayEquals( new String[] { "one", null, "def", "two" }, session.find( EntityWithArrays.class, 2L ).getTheArray() );
			assertArrayEquals( sparse, session.find( EntityWithArrays.class, 3L ).getTheArray() );
		} );
	}

	@Test
	public void testFlatAdjacent(SessionFactoryScope scope) {
		checkFlat( scope, 2, new String[] { "one", "two" }, new String[] { "one", "two", "def" } );
	}

	@Test
	public void testFlatGap(SessionFactoryScope scope) {
		checkFlat( scope, 4, new String[] { "one", null, null, "two" }, new String[] { "one", null, "def", "two" } );
	}

	private void checkFlat(SessionFactoryScope scope, int position, String[] empty, String[] populated) {
		scope.inTransaction( session -> {
			final int updated = session.createNativeMutationQuery( """
					update EntityWithArrays set the_array = array(
					    select case when i.idx = cast(:position as integer) then cast(:second as varchar)
					                when i.idx = 1 then cast(:first as varchar)
					                when i.idx <= cardinality(the_array) then the_array[i.idx]
					           end
					    from system_range(1, 1000) i(idx)
					    where i.idx <= greatest(coalesce(cardinality(the_array), 0), 1, cast(:position as integer))
					    order by i.idx
					)
					""" )
					.setParameter( "position", position )
					.setParameter( "first", "one" )
					.setParameter( "second", "two" )
					.executeUpdate();
			assertEquals( 3, updated );
		} );
		scope.inTransaction( session -> {
			assertArrayEquals( empty, session.find( EntityWithArrays.class, 1L ).getTheArray() );
			assertArrayEquals( populated, session.find( EntityWithArrays.class, 2L ).getTheArray() );
			assertArrayEquals( empty, session.find( EntityWithArrays.class, 3L ).getTheArray() );
		} );
	}

	@Test
	public void testNativeSingle(SessionFactoryScope scope) {
		checkNative( scope, "the_array[1] = 'one'", null );
	}

	@Test
	public void testNativePair(SessionFactoryScope scope) {
		checkNative( scope, "the_array[1] = 'one', the_array[2] = 'two'", "two" );
	}

	@Test
	public void testNativeWhole(SessionFactoryScope scope) {
		checkNative( scope, "the_array = array['one','two','def']", "two" );
	}

	private void checkNative(SessionFactoryScope scope, String assignment, String middle) {
		scope.inTransaction( session -> {
			final int updated = session.createNativeMutationQuery(
					"update EntityWithArrays set " + assignment + " where id = 2" )
					.executeUpdate();
			assertEquals( 1, updated );
		} );
		scope.inTransaction( session -> {
			assertArrayEquals( new String[] { "one", middle, "def" }, session.find( EntityWithArrays.class, 2L ).getTheArray() );
		} );
	}

	@Test
	public void testControlPlain(SessionFactoryScope scope) {
		checkExpression( scope, "['one', 'two', 'def']", "two" );
	}

	@Test
	public void testControlConstant(SessionFactoryScope scope) {
		checkExpression( scope, "array_set(['abc', 'two', 'def'], 1, 'one')", "two" );
	}

	@Test
	public void testControlColumn(SessionFactoryScope scope) {
		checkExpression( scope, "array_set(e.theArray, 1, 'one')", null );
	}

	@Test
	public void testControlNestedColumn(SessionFactoryScope scope) {
		checkExpression( scope, "array_set(array_set(e.theArray, 1, 'one'), 2, 'two')", "two" );
	}

	private void checkExpression(SessionFactoryScope scope, String expression, String middle) {
		scope.inTransaction( session -> {
			final int updated = session.createMutationQuery(
					"update EntityWithArrays e set e.theArray = " + expression + " where e.id = 2" )
					.executeUpdate();
			assertEquals( 1, updated );
		} );
		scope.inTransaction( session -> {
			assertArrayEquals( new String[] { "one", middle, "def" }, session.find( EntityWithArrays.class, 2L ).getTheArray() );
		} );
	}

	@Test
	public void testExplicitArrayUpdate(SessionFactoryScope scope) {
		checkArrayUpdate( scope, "e.theArray = array_set(array_set(e.theArray, 1, :first), :position, 'two'), e.theLabel = A" );
	}

	@Test
	public void testLiteralArrayUpdate(SessionFactoryScope scope) {
		checkArrayUpdate( scope, "e.theArray = array_set(array_set(e.theArray, 1, 'one'), 2, 'two'), e.theLabel = A" );
	}

	@Test
	public void testSingleArrayUpdate(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final int updated = session.createMutationQuery(
					"update EntityWithArrays e set e.theArray = array_set(e.theArray, :position, :first), e.theLabel = A" )
					.setParameter( "first", "one" )
					.setParameter( "position", 1 )
					.executeUpdate();
			assertEquals( 3, updated );
		} );
		scope.inTransaction( session -> {
			assertArrayEquals( new String[] { "one", null, "def" }, session.find( EntityWithArrays.class, 2L ).getTheArray() );
		} );
	}

	@Test
	@JiraKey("HHH-18082")
	public void testIndexedArrayUpdate(SessionFactoryScope scope) {
		checkArrayUpdate( scope, "e.theArray[1] = :first, e.theLabel = A, e.theArray[:position] = 'two'" );
	}

	private void checkArrayUpdate(SessionFactoryScope scope, String assignments) {
		scope.inTransaction( session -> {
			final var query = session.createMutationQuery( "update EntityWithArrays e set " + assignments );
			if ( assignments.contains( ":first" ) ) {
				query.setParameter( "first", "one" );
				query.setParameter( "position", 2 );
			}
			final int updated = query.executeUpdate();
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
