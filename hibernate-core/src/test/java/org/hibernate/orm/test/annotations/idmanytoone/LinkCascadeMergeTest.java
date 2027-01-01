package org.hibernate.orm.test.annotations.idmanytoone;

import java.io.Serializable;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.FetchType.LAZY;
import static org.assertj.core.api.Assertions.assertThat;

@JiraKey("HHH-11026")
@DomainModel(annotatedClasses = { LinkCascadeMergeTest.Student.class, LinkCascadeMergeTest.Course.class,
		LinkCascadeMergeTest.Enrollment.class })
@SessionFactory
class LinkCascadeMergeTest {
	enum Operation { PERSIST, MERGE_STUDENT, MERGE_COURSE, SYNCHRONIZE }

	@ParameterizedTest
	@EnumSource(Operation.class)
	void sharedLink(Operation operation, SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var student = new Student();
			final var course = new Course();
			session.persist( student );
			session.persist( course );
			final var link = new Enrollment();
			link.student = student;
			link.course = course;
			student.courses.add( link );
			course.students.add( link );
			switch ( operation ) {
				case PERSIST -> session.persist( link );
				case MERGE_STUDENT -> session.merge( student );
				case MERGE_COURSE -> session.merge( course );
				case SYNCHRONIZE -> {
					session.merge( student );
					course.students.clear();
					course.students.add( student.courses.iterator().next() );
				}
			}
			final boolean shared = student.courses.iterator().next() == course.students.iterator().next();
			try {
				session.flush();
			}
			catch (RuntimeException failure) {
				if ( !shared ) {
					throw new AssertionError( "Different link instances at flush", failure );
				}
				throw failure;
			}
			session.clear();
			assertThat( session.createSelectionQuery(
					"from Enrollment e where e.student.id = :student and e.course.id = :course", Enrollment.class )
					.setParameter( "student", student.id ).setParameter( "course", course.id ).getResultList() )
					.hasSize( 1 );
		} );
	}

	@Entity(name = "LinkStudent")
	static class Student {
		@Id @GeneratedValue int id;
		@OneToMany(mappedBy = "student", cascade = ALL)
		Set<Enrollment> courses = new HashSet<>();
	}

	@Entity(name = "LinkCourse")
	static class Course {
		@Id @GeneratedValue int id;
		@OneToMany(mappedBy = "course", cascade = ALL)
		Set<Enrollment> students = new HashSet<>();
	}

	@Entity(name = "Enrollment")
	static class Enrollment implements Serializable {
		@Id @ManyToOne(fetch = LAZY) Student student;
		@Id @ManyToOne(fetch = LAZY) Course course;
	}
}
