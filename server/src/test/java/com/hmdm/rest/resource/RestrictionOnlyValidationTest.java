package com.hmdm.rest.resource;

import com.hmdm.persistence.domain.Application;
import com.hmdm.persistence.domain.ApplicationVersion;
import org.junit.Test;
import static org.junit.Assert.*;

public class RestrictionOnlyValidationTest {
    @Test public void requiresNameAndValidPackage() {
        Application app = new Application();
        app.setPkg("com.example.app");
        assertFalse(ApplicationResource.validRestrictionOnly(app));
        app.setName("Example");
        assertTrue(ApplicationResource.validRestrictionOnly(app));
        app.setPkg("not a package");
        assertFalse(ApplicationResource.validRestrictionOnly(app));
    }

    @Test public void restrictionOnlyVersionCannotBeInstalledUntilItHasAnApk() {
        ApplicationVersion version = new ApplicationVersion();
        version.setVersion("restriction-only");
        assertTrue(ConfigurationResource.isRestrictionOnly(version));
        version.setUrl("https://example.com/app.apk");
        assertFalse(ConfigurationResource.isRestrictionOnly(version));
    }
}
