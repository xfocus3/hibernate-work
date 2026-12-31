package org.hibernate.orm.test.bytecode.enhancement.superclass;

import java.util.List;

import org.hibernate.bytecode.enhance.spi.UnloadedClass;
import org.hibernate.engine.spi.ExtendedSelfDirtinessTracker;
import org.hibernate.engine.spi.SelfDirtinessTracker;

import org.hibernate.testing.bytecode.enhancement.CustomEnhancementContext;
import org.hibernate.testing.bytecode.enhancement.EnhancerTestContext;
import org.hibernate.testing.bytecode.enhancement.extension.BytecodeEnhanced;
import org.hibernate.testing.orm.junit.JiraKey;
import org.junit.jupiter.api.Test;

import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hibernate.bytecode.enhance.spi.EnhancerConstants.TRACKER_FIELD_NAME;

@BytecodeEnhanced
@CustomEnhancementContext(InheritedTrackerTest.SelectiveContext.class)
@JiraKey("HHH-18015")
public class InheritedTrackerTest {
	@Test
	void parentDeclaresTracker() {
		assertThat( Parent.class.getDeclaredFields() ).extracting( field -> field.getName() )
				.contains( TRACKER_FIELD_NAME );
	}

	@Test
	void childDoesNotRedeclareTracker() {
		assertThat( Child.class.getDeclaredFields() ).extracting( field -> field.getName() )
				.doesNotContain( TRACKER_FIELD_NAME );
	}

	@Test
	void writesAtBothLevelsShareDirtyState() {
		final Child child = new Child();
		final SelfDirtinessTracker tracker = (SelfDirtinessTracker) child;
		child.setLabel( "base" );
		child.setDetail( "child" );
		assertThat( tracker.$$_hibernate_getDirtyAttributes() ).containsExactlyInAnyOrder( "label", "detail" );
		tracker.$$_hibernate_clearDirtyAttributes();
		assertThat( tracker.$$_hibernate_hasDirtyAttributes() ).isFalse();
	}

	@Test
	void mappedSuperclassDoesNotReplaceEntityTracker() {
		assertThat( MappedChild.class.getDeclaredFields() ).extracting( field -> field.getName() )
				.contains( TRACKER_FIELD_NAME );
	}

	@Test
	void childOfExcludedParentStillTracksWrites() {
		assertThat( new ExcludedParent() ).isNotInstanceOf( SelfDirtinessTracker.class );
		final IncludedChild child = new IncludedChild();
		child.setLabel( "included" );
		assertThat( ( (SelfDirtinessTracker) child ).$$_hibernate_getDirtyAttributes() ).containsExactly( "label" );
	}

	@Test
	void childCanIntroduceCollectionTracking() {
		assertThat( new CollectionChild() ).isInstanceOf( ExtendedSelfDirtinessTracker.class );
	}

	public static class SelectiveContext extends EnhancerTestContext {
		@Override
		public boolean isEntityClass(UnloadedClass type) {
			return !type.getName().equals( ExcludedParent.class.getName() ) && super.isEntityClass( type );
		}
	}

	@MappedSuperclass
	public static class MappedBase {
		@Id
		Long id;
	}

	@Entity
	public static class MappedChild extends MappedBase {
		String label;
	}

	@Entity
	public static class ExcludedParent {
		@Id
		Long id;
	}

	@Entity
	public static class IncludedChild extends ExcludedParent {
		String label;

		void setLabel(String label) {
			this.label = label;
		}
	}

	@Entity
	public static class CollectionChild extends Parent {
		@ElementCollection
		List<String> tags;
	}

	@Entity
	public static class Parent {
		@Id
		Long id;
		String label;

		void setLabel(String label) {
			this.label = label;
		}
	}

	@Entity
	public static class Child extends Parent {
		String detail;

		void setDetail(String detail) {
			this.detail = detail;
		}
	}
}
