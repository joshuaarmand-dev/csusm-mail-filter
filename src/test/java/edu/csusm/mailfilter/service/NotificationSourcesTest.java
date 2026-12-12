package edu.csusm.mailfilter.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationSourcesTest {

    @Test
    void canvasNotificationsAreRecognized() {
        assertTrue(NotificationSources.isCanvas("instructure.com"));
        assertTrue(NotificationSources.isCanvas("csusm.instructure.com"));
    }

    @Test
    void canvasLookalikesAreNot() {
        assertFalse(NotificationSources.isCanvas("instructure-canvas.com"));
        assertFalse(NotificationSources.isCanvas("csusm.edu"));
    }

    @Test
    void teamsNotificationsAreRecognized() {
        assertTrue(NotificationSources.isTeams("teams.mail.microsoft", "Microsoft Teams"));
        assertTrue(NotificationSources.isTeams("email.teams.microsoft.com", ""));
        assertTrue(NotificationSources.isTeams("microsoft.com", "Microsoft Teams"));
    }

    @Test
    void otherMicrosoftMailIsNotTeams() {
        assertFalse(NotificationSources.isTeams("accountprotection.microsoft.com", "Microsoft account team"));
        assertFalse(NotificationSources.isTeams("microsoft.com", "Microsoft Store"));
        assertFalse(NotificationSources.isTeams("teams-microsoft.com", "Microsoft Teams"));
    }
}
