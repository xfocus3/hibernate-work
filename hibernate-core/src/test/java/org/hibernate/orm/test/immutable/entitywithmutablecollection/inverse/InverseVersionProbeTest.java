package org.hibernate.orm.test.immutable.entitywithmutablecollection.inverse;

import org.hibernate.orm.test.immutable.entitywithmutablecollection.AbstractEntityWithOneToManyTest;
import org.hibernate.orm.test.immutable.entitywithmutablecollection.Contract;
import org.hibernate.orm.test.immutable.entitywithmutablecollection.Party;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DomainModel(xmlMappings = "org/hibernate/orm/test/immutable/entitywithmutablecollection/inverse/ContractVariationVersioned.xml")
public class InverseVersionProbeTest extends InverseVersionProbeBase {
}

@DomainModel(xmlMappings = "org/hibernate/orm/test/immutable/entitywithmutablecollection/inverse/ContractVariationVersionedOneToManyJoin.xml")
class InverseVersionJoinProbeTest extends InverseVersionProbeBase {
}

abstract class InverseVersionProbeBase extends AbstractEntityWithOneToManyTest {
	@Test
	void reloadAfterAddingExistingChild(SessionFactoryScope scope) {
		final var parent = new Contract( null, "gail", "phone" );
		final var child = new Party( "party" );
		scope.inTransaction( session -> {
			session.persist( parent );
			session.persist( child );
		} );
		final long version = parent.getVersion();
		scope.inTransaction( session -> {
			final var managed = session.find( Contract.class, parent.getId() );
			assertTrue( managed.getParties().isEmpty() );
			final var existing = session.find( Party.class, child.getId() );
			assertTrue( session.isReadOnly( existing ) );
			managed.addParty( existing );
		} );
		scope.inTransaction( session -> {
			final var reloaded = session.find( Contract.class, parent.getId() );
			assertTrue( reloaded.getParties().isEmpty() );
			assertEquals( version, reloaded.getVersion() );
		} );
	}
}
