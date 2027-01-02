package org.hibernate.orm.test.mapping;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;

import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import org.hibernate.boot.model.TypeContributions;
import org.hibernate.boot.model.TypeContributor;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.usertype.UserType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@JiraKey("HHH-19499")
@DomainModel(annotatedClasses = UserTypeElementTargetTest.Holder.class,
		typeContributors = UserTypeElementTargetTest.Contributor.class)
@SessionFactory
class UserTypeElementTargetTest {
	@Test
	void scalar(SessionFactoryScope scope) {
		var holder = new Holder();
		holder.id = 1;
		holder.scalar = new Code( 21 );
		scope.inTransaction( session -> session.persist( holder ) );
		scope.inTransaction( session -> assertEquals( 21, session.find( Holder.class, 1 ).scalar.number ) );
	}

	@Test
	void inferred(SessionFactoryScope scope) {
		var holder = new Holder();
		holder.id = 2;
		holder.inferred.add( new Code( 21 ) );
		scope.inTransaction( session -> session.persist( holder ) );
		scope.inTransaction( session -> assertEquals( 21,
				session.find( Holder.class, 2 ).inferred.iterator().next().number ) );
	}

	@Test
	void explicit(SessionFactoryScope scope) {
		var holder = new Holder();
		holder.id = 3;
		holder.explicit.add( new Code( 21 ) );
		scope.inTransaction( session -> session.persist( holder ) );
		scope.inTransaction( session -> assertEquals( 21,
				session.find( Holder.class, 3 ).explicit.iterator().next().number ) );
	}

	@Entity(name = "CodeHolder")
	public static class Holder {
		@Id int id;
		@Column(name = "scalar_code")
		Code scalar;
		@ElementCollection
		@Column(name = "inferred_code")
		Collection<Code> inferred = new ArrayList<>();
		@ElementCollection(targetClass = Code.class)
		@Column(name = "explicit_code")
		Collection<Code> explicit = new ArrayList<>();
	}

	public static final class Code {
		final int number;

		Code(int number) {
			this.number = number;
		}
	}

	public static class Contributor implements TypeContributor {
		@Override
		public void contribute(TypeContributions contributions, ServiceRegistry registry) {
			contributions.contributeType( new CodeType() );
		}
	}

	public static class CodeType implements UserType<Code> {
		@Override
		public int getSqlType() {
			return Types.NUMERIC;
		}

		@Override
		public Class<Code> returnedClass() {
			return Code.class;
		}

		@Override
		public boolean isMutable() {
			return false;
		}

		@Override
		public Code deepCopy(Code value) {
			return value;
		}

		@Override
		public Code nullSafeGet(ResultSet rs, int position, WrapperOptions options) throws SQLException {
			int number = rs.getInt( position );
			return rs.wasNull() ? null : new Code( number );
		}

		@Override
		public void nullSafeSet(PreparedStatement st, Code value, int position, WrapperOptions options)
				throws SQLException {
			if ( value == null ) {
				st.setNull( position, getSqlType() );
			}
			else {
				st.setInt( position, value.number );
			}
		}
	}
}
