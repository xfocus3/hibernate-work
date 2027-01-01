package org.hibernate.community.dialect.temptable.internal;

import org.hibernate.dialect.temptable.spi.StandardLocalTemporaryTableStrategy;
import org.hibernate.query.sqm.mutation.spi.AfterUseAction;

/**
 * Ingres calls the tables global, but only the declaring session can see them.
 *
 * @author Steve Ebersole
 */
public class IngresLocalTemporaryTableStrategy extends StandardLocalTemporaryTableStrategy {

	public static final IngresLocalTemporaryTableStrategy INSTANCE = new IngresLocalTemporaryTableStrategy();

	@Override
	public String adjustTemporaryTableName(String desiredTableName) {
		return "session." + desiredTableName;
	}

	@Override
	public String getTemporaryTableCreateOptions() {
		return "on commit preserve rows with norecovery";
	}

	@Override
	public boolean isTemporaryTableClearedOnCommit() {
		return false;
	}

	@Override
	public String getTemporaryTableCreateCommand() {
		return "declare global temporary table";
	}

	@Override
	public AfterUseAction getTemporaryTableAfterUseAction() {
		return AfterUseAction.DROP;
	}
}
