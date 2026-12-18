package net.geant.nmaas.portal.persistence.entity;

import com.fasterxml.jackson.databind.ObjectMapper;
import net.geant.nmaas.portal.api.i18n.api.I18nDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.platform.commons.util.StringUtils;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class InternationalizationTest {

    private I18nDto internationalization;

    private InternationalizationSimple internationalizationSimple;

    private static final String CONTENT = """
            {
              "NAVBAR": {
                "MARKET": "Applications",
                "SUBSCRIPTIONS": "Subscriptions",
                "INSTANCES": "Instances",
                "MANAGEMENT": "Management",
                "DOMAINS": "Domains",
                "USERS": "Users",
                "INVENTORY": "External components",
                "MONITOR": "Monitoring",
                "SETTINGS": "Settings",
                "PROFILE": "Profile",
                "LOGOUT": "Logout",
                "LOGIN_REGISTER": "Login | Register",
                "LANGUAGE": "Language",
                "ABOUT": "About",
                "BACK": "Back to Home Page",
                "LANGUAGES": "Languages"
              }
            }""";

    @BeforeEach
    void setup() {
        this.internationalization = new I18nDto("english", true, CONTENT);
    }

    @Test
    void internationalizationShouldDeserializeToInternationalizationSimple() {
        this.internationalizationSimple = this.internationalization.getAsInternationalizationSimple();
        assertTrue(StringUtils.isNotBlank(internationalization.getContent()));
        assertEquals(internationalization.getLanguage(), internationalizationSimple.getLanguage());
        assertEquals(internationalization.isEnabled(), internationalizationSimple.isEnabled());
        assertFalse(internationalizationSimple.getLanguageNodes().isEmpty());
    }

    @Test
    void InternationalizationSimpleShouldSerializeToInternationalization() {
        this.internationalizationSimple = this.internationalization.getAsInternationalizationSimple();
        I18nDto test = this.internationalizationSimple.getAsI18nDto();
        assertEquals(internationalization.getLanguage(), test.getLanguage());
        assertEquals(internationalization.isEnabled(), test.isEnabled());
        ObjectMapper om = new ObjectMapper();
        try {
            assertEquals(om.readTree(internationalization.getContent()), om.readTree(test.getContent()));
        } catch (IOException _) {
            fail();
        }
    }

}
