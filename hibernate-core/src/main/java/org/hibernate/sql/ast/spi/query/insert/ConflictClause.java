package org.hibernate.sql.ast.spi.query.insert;

import java.util.List;

import org.hibernate.sql.ast.spi.query.expression.ColumnReference;
import org.hibernate.sql.ast.spi.query.predicate.Predicate;
import org.hibernate.sql.ast.spi.query.update.Assignment;

import jakarta.annotation.Nullable;

/**
 * @since 6.5
 */
public class ConflictClause {
	private final @Nullable String constraintName;
	private final List<String> constraintColumnNames;
	private final List<ColumnReference> constraintColumns;
	private final List<Assignment> assignments;
	private final @Nullable Predicate predicate;

	public ConflictClause(
			@Nullable String constraintName,
			List<String> constraintColumnNames,
			List<Assignment> assignments,
			@Nullable Predicate predicate) {
		this( constraintName, constraintColumnNames, List.of(), assignments, predicate );
	}

	public static ConflictClause fromColumns(
			@Nullable String constraintName,
			List<ColumnReference> columns,
			List<Assignment> assignments,
			@Nullable Predicate predicate) {
		return new ConflictClause( constraintName, columns.stream().map( ColumnReference::getSelectableName ).toList(),
				columns, assignments, predicate );
	}

	private ConflictClause(
			@Nullable String constraintName,
			List<String> constraintColumnNames,
			List<ColumnReference> constraintColumns,
			List<Assignment> assignments,
			@Nullable Predicate predicate) {
		this.constraintColumns = constraintColumns;
		this.constraintName = constraintName;
		this.constraintColumnNames = constraintColumnNames;
		this.assignments = assignments;
		this.predicate = predicate;
	}

	public @Nullable String getConstraintName() {
		return constraintName;
	}

	public List<String> getConstraintColumnNames() {
		return constraintColumnNames;
	}

	public List<ColumnReference> getConstraintColumns() {
		return constraintColumns;
	}

	public List<Assignment> getAssignments() {
		return assignments;
	}

	public boolean isDoNothing() {
		return assignments.isEmpty();
	}

	public boolean isDoUpdate() {
		return !assignments.isEmpty();
	}

	public @Nullable Predicate getPredicate() {
		return predicate;
	}
}
