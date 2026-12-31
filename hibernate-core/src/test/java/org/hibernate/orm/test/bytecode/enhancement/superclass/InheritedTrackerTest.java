/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Red Hat Inc. and Hibernate Authors
 */
package org.hibernate.orm.test.bytecode.enhancement.superclass;

import org.hibernate.engine.spi.SelfDirtinessTracker;

import org.hibernate.testing.bytecode.enhancement.extension.BytecodeEnhanced;
import org.hibernate.testing.orm.junit.JiraKey;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hibernate.bytecode.enhance.spi.EnhancerConstants.TRACKER_FIELD_NAME;

@BytecodeEnhanced
@JiraKey("HHH-18015")
public class InheritedTrackerTest {
	@Test
	void trackerStorageIsDeclaredOnlyOnce() {
		assertThat( Parent.class.getDeclaredFields() ).extracting( field -> field.getName() )
				.contains( TRACKER_FIELD_NAME );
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
