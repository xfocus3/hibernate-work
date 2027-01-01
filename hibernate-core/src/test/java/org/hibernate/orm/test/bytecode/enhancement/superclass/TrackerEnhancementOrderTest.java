package org.hibernate.orm.test.bytecode.enhancement.superclass;

import java.util.LinkedHashMap;
import java.util.Map;

import org.hibernate.bytecode.enhance.internal.EnhancementPipeline;
import org.hibernate.bytecode.enhance.spi.DefaultEnhancementModel;
import org.hibernate.bytecode.enhance.spi.EnhancementEnvironment;
import org.hibernate.bytecode.enhance.spi.EnhancementOptions;
import org.hibernate.bytecode.internal.BytecodeProviderInitiator;

import org.hibernate.testing.orm.junit.JiraKey;
import org.junit.jupiter.api.Test;

import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.pool.TypePool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hibernate.bytecode.enhance.spi.EnhancerConstants.TRACKER_FIELD_NAME;

@JiraKey("HHH-18015")
class TrackerEnhancementOrderTest {
	private static final Class<?> PARENT = InheritedTrackerTest.Parent.class;
	private static final Class<?> CHILD = InheritedTrackerTest.Child.class;

	@Test
	void parentFirst() throws Exception {
		assertSingleTracker( enhance( PARENT, CHILD ) );
	}

	@Test
	void childFirst() throws Exception {
		assertSingleTracker( enhance( CHILD, PARENT ) );
	}

	@Test
	void parentOutsideSourceSet() throws Exception {
		assertThat( trackerCount( enhance( CHILD ), CHILD ) ).isOne();
	}

	@Test
	void dirtyTrackingDisabled() throws Exception {
		final var pool = transform( EnhancementOptions.of( false, true, false ), PARENT, CHILD );
		assertThat( trackerCount( pool, PARENT ) ).isZero();
		assertThat( trackerCount( pool, CHILD ) ).isZero();
	}

	@Test
	void discoveredParentUsesDifferentOptions() throws Exception {
		final var pool = transform( EnhancementOptions.of( true, false, false ),
				EnhancementOptions.of( false, true, false ), CHILD, PARENT );
		assertThat( trackerCount( pool, PARENT ) ).isZero();
		assertThat( trackerCount( pool, CHILD ) ).isOne();
	}

	private static void assertSingleTracker(TypePool pool) {
		assertThat( trackerCount( pool, PARENT ) ).as( "parent" ).isOne();
		assertThat( trackerCount( pool, CHILD ) ).as( "child" ).isZero();
	}

	private static long trackerCount(TypePool pool, Class<?> type) {
		return pool.describe( type.getName() ).resolve().getDeclaredFields().stream()
				.filter( field -> field.getName().equals( TRACKER_FIELD_NAME ) ).count();
	}

	private static TypePool enhance(Class<?>... classes) throws Exception {
		return transform( EnhancementOptions.of( true, false, false ), classes );
	}

	private static TypePool transform(EnhancementOptions options, Class<?>... classes) throws Exception {
		return transform( options, options, classes );
	}

	private static TypePool transform(EnhancementOptions options, EnhancementOptions parentOptions, Class<?>... classes)
			throws Exception {
		final ClassLoader loader = TrackerEnhancementOrderTest.class.getClassLoader();
		final var provider = BytecodeProviderInitiator.buildDefaultBytecodeProvider();
		final var session = provider.createEnhancementSession(
				new DefaultEnhancementModel(), EnhancementEnvironment.forClassLoader( loader ) );
		final Map<String, byte[]> source = new LinkedHashMap<>();
		try ( var pipeline = new EnhancementPipeline( session, options, true, false ) ) {
			final var enhancer = pipeline.managedPass();
			for ( Class<?> type : classes ) {
				final byte[] bytes = ClassFileLocator.ForClassLoader.read( type );
				source.put( type.getName(), bytes );
				enhancer.discoverTypes( type.getName(), bytes );
			}
			for ( var entry : source.entrySet() ) {
				final var selected = parentOptions != options && entry.getKey().equals( PARENT.getName() )
						? session.createEnhancer( parentOptions )
						: enhancer;
				final byte[] enhanced = selected.enhance( entry.getKey(), entry.getValue() );
				assertThat( enhanced ).as( entry.getKey() ).isNotNull();
				entry.setValue( enhanced );
			}
		}
		return TypePool.Default.of( new ClassFileLocator.Compound(
				new ClassFileLocator.Simple( source ), ClassFileLocator.ForClassLoader.of( loader ) ) );
	}
}
