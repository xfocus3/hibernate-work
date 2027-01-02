package org.hibernate.orm.test.schemavalidation;

import java.time.Duration;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.dialect.OracleDialect;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

@JiraKey("HHH-19546")
@RequiresDialect(OracleDialect.class)
@DomainModel(annotatedClasses = OracleIntervalValidationTest.History.class)
@SessionFactory
class OracleIntervalValidationTest {
	@Test
	void validateDayToSecond(SessionFactoryScope scope) throws Exception {
		scope.getSessionFactory().getSchemaManager().validate();
	}

	@Test
	void rejectOtherTypes(SessionFactoryScope scope) {
		var dialect = scope.getSessionFactory().getJdbcServices().getDialect();
		// Oracle reports INTERVAL YEAR TO MONTH as -103.
		assertFalse( dialect.equivalentTypes( SqlTypes.INTERVAL_SECOND, -103 ) );
		assertFalse( dialect.equivalentTypes( SqlTypes.INTERVAL_SECOND, SqlTypes.NUMERIC ) );
	}

	@Entity(name = "History")
	@Table(name = "IntervalHistory")
	static class History {
		@Id Long id;
		@JdbcTypeCode(SqlTypes.INTERVAL_SECOND)
		@Column(columnDefinition = "INTERVAL DAY TO SECOND(2)", nullable = false, updatable = false)
		Duration elapsed;
	}
}
