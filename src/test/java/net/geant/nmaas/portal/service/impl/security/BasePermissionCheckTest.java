package net.geant.nmaas.portal.service.impl.security;

import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.service.AclService.Permissions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.Serializable;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class BasePermissionCheckTest {

	User user = mock(User.class);
	
	BasePermissionCheck bpch = null;

	Set<Permissions> perms = null;
	Set<Permissions> emptyPerms = null;
	
	@BeforeEach
	void setUp() {
		perms = new HashSet<Permissions>();
		perms.addAll(Arrays.asList(new Permissions[] { Permissions.CREATE, Permissions.OWNER }));
		perms = Collections.unmodifiableSet(perms);
		
		emptyPerms = Collections.unmodifiableSet(new HashSet<Permissions>());		
		
		bpch = new BasePermissionCheck() {
			@Override
			public boolean supports(String targetType) {
				return "supported".equalsIgnoreCase(targetType);
			}

			@Override
			protected void setupMatrix() {
				// no permission matrix needed; this test stub returns a fixed permission set from evaluatePermissions
			}

			@Override
			protected Set<Permissions> evaluatePermissions(User user, Serializable targetId, String targetType) {
				return perms;
			}
		};
		
	}

	@AfterEach
	void tearDown() {
		bpch = null;
	}

	@Test
	final void testHasPermissionSetOfPermissionsPermissions() {
		
		assertTrue(bpch.hasPermission(perms, Permissions.ANY));
		assertFalse(bpch.hasPermission(emptyPerms, Permissions.ANY));
		assertFalse(bpch.hasPermission(emptyPerms, Permissions.OWNER));
		
		assertTrue(bpch.hasPermission(perms, Permissions.CREATE));
		assertFalse(bpch.hasPermission(perms,Permissions.WRITE));
		
	}

	@Test
	final void testHasPermissionSetOfPermissionsPermissionsArray() {
		
		assertTrue(bpch.hasPermission(perms, new Permissions[] { Permissions.WRITE, Permissions.CREATE }));
		assertFalse(bpch.hasPermission(perms, new Permissions[] { Permissions.DELETE, Permissions.READ }));
		
		assertTrue(bpch.hasPermission(perms, new Permissions[] { Permissions.ANY }));
		assertFalse(bpch.hasPermission(emptyPerms, new Permissions[] { Permissions.ANY }));
		assertFalse(bpch.hasPermission(emptyPerms, new Permissions[] { Permissions.WRITE, Permissions.CREATE }));
	}

	@Test
	final void testCheckUserSerializableStringPermissions() {
		assertTrue(bpch.check(user, 1, "supported", Permissions.OWNER));
		assertFalse(bpch.check(user, 1, "notSupported", Permissions.OWNER));
		
		assertFalse(bpch.check(user, 1, "supported", Permissions.WRITE));
		assertFalse(bpch.check(user, 1, "notSupported", Permissions.WRITE));
		
		assertTrue(bpch.check(user, 1, "supported", Permissions.ANY));
		assertFalse(bpch.check(user, 1, "notSupported", Permissions.ANY));
	}

	@Test
	final void testCheckUserSerializableStringPermissionsArray() {
		assertTrue(bpch.check(user, 1, "supported", new Permissions[] { Permissions.OWNER, Permissions.READ }));
		assertFalse(bpch.check(user, 1, "notSupported", new Permissions [] { Permissions.OWNER, Permissions.ANY} ));
		
		assertFalse(bpch.check(user, 1, "supported", new Permissions[] { Permissions.WRITE, Permissions.READ }));
		assertFalse(bpch.check(user, 1, "notSupported", new Permissions[] { Permissions.WRITE, Permissions.READ }));
		
		assertTrue(bpch.check(user, 1, "supported", new Permissions[] { Permissions.ANY }));
		assertFalse(bpch.check(user, 1, "notSupported", new Permissions[] {Permissions.ANY}));
	}

}
