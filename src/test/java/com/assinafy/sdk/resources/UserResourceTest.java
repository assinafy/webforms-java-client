package com.assinafy.sdk.resources;

import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.NotificationPreferences;
import okhttp3.OkHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserResourceTest extends MockApiTest {

    private UserResource resource;

    @BeforeEach
    void setUp() {
        resource = new UserResource(new OkHttpClient(), server.url("/").toString());
    }

    @Test
    void selfPreferencesUpdateAndStatsUseDocumentedContracts() throws Exception {
        server.enqueue(okJson(Map.of("id", "u1", "name", "Bill", "email", "bill@example.com",
                "is_email_verified", true, "is_password_set", true)));
        server.enqueue(okJson(Map.of("DocumentCompleted", true, "SignerDeclined", true)));
        server.enqueue(okJson(Map.of("DocumentCompleted", false, "SignerDeclined", true)));
        server.enqueue(okJson(List.of(Map.of("period", "2026-08-20", "documents_certified", 2))));

        var self = resource.getSelf();
        assertThat(self.getEmailVerified()).isTrue();
        assertThat(self.getPasswordSet()).isTrue();
        assertThat(resource.getNotificationPreferences().getDocumentCompleted()).isTrue();
        var updated = resource.updateNotificationPreferences(
                new NotificationPreferences().setDocumentCompleted(false));
        assertThat(updated.getDocumentCompleted()).isFalse();
        assertThat(resource.stats(Map.of("granularity", "daily", "month", "2026-08")))
                .singleElement().extracting(row -> row.getDocumentsCertified()).isEqualTo(2);

        assertThat(server.takeRequest().getPath()).isEqualTo("/users/self");
        assertThat(server.takeRequest().getPath()).isEqualTo("/users/self/notification-preferences");
        var update = server.takeRequest();
        assertThat(update.getMethod()).isEqualTo("PUT");
        assertThat(update.getBody().readUtf8()).isEqualTo("{\"DocumentCompleted\":false}");
        assertThat(server.takeRequest().getPath())
                .contains("/users/self/stats?").contains("granularity=daily").contains("month=2026-08");
    }

    @Test
    void getSelfAlsoAcceptsNestedUserEnvelope() throws Exception {
        server.enqueue(okJson(Map.of(
                "user", Map.of("id", "u1", "email", "bill@example.com"),
                "accounts", List.of(Map.of("id", "a1")))));

        var self = resource.getSelf();

        assertThat(self.getEmail()).isEqualTo("bill@example.com");
        assertThat(self.getAccounts()).singleElement().extracting(account -> account.getId()).isEqualTo("a1");
    }

    @Test
    void updatePreferencesRejectsNull() {
        assertThatThrownBy(() -> resource.updateNotificationPreferences(null))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void updatePreferencesRejectsEmptyObjectWithoutRequest() {
        assertThatThrownBy(() -> resource.updateNotificationPreferences(new NotificationPreferences()))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("At least one");
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void updatePreferencesUsesAllCaseSensitiveKeys() throws Exception {
        NotificationPreferences all = new NotificationPreferences()
                .setDocumentCompleted(true)
                .setSignerDeclined(false)
                .setDocumentCancelled(true)
                .setDocumentAboutToExpire(false)
                .setDocumentExpired(true)
                .setDocumentExpirationReset(false)
                .setDocumentProcessingFailed(true)
                .setTemplateProcessingFailed(false)
                .setSignerWhatsappFailed(true)
                .setSignerEmailFailed(false)
                .setContractRenewalNotice(false)
                .setContractExpiring(true)
                .setContractExpired(false)
                .setContractRenewed(true)
                .setPlanLimitNear(false)
                .setPlanLimitReached(true);
        server.enqueue(okJson(MAPPER.convertValue(all, Map.class)));

        NotificationPreferences response = resource.updateNotificationPreferences(all);
        String body = server.takeRequest().getBody().readUtf8();

        assertThat(MAPPER.readTree(body).fieldNames()).toIterable().containsExactlyInAnyOrder(
                "DocumentCompleted", "SignerDeclined", "DocumentCancelled", "DocumentAboutToExpire",
                "DocumentExpired", "DocumentExpirationReset", "DocumentProcessingFailed",
                "TemplateProcessingFailed", "SignerWhatsappFailed", "SignerEmailFailed", "ContractRenewalNotice",
                "ContractExpiring", "ContractExpired", "ContractRenewed", "PlanLimitNear", "PlanLimitReached");
        assertThat(response.getSignerWhatsappFailed()).isTrue();
        assertThat(response.getSignerEmailFailed()).isFalse();
        assertThat(response.getTemplateProcessingFailed()).isFalse();
        assertThat(response.getContractRenewalNotice()).isFalse();
        assertThat(response.getContractExpiring()).isTrue();
        assertThat(response.getContractExpired()).isFalse();
        assertThat(response.getContractRenewed()).isTrue();
        assertThat(response.getPlanLimitNear()).isFalse();
        assertThat(response.getPlanLimitReached()).isTrue();
    }
}
