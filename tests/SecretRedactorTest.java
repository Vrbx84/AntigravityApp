import com.agy.util.SecretRedactor;

public final class SecretRedactorTest {
    private static void assertRedacted(String input, String secretFragment, String label) {
        String out = SecretRedactor.redact(input);
        if (out.contains(secretFragment)) {
            throw new AssertionError("FAIL [" + label + "]: secret leaked in output: " + out);
        }
        if (!out.contains("[REDACTED]")) {
            throw new AssertionError("FAIL [" + label + "]: missing [REDACTED] marker: " + out);
        }
    }

    public static void main(String[] args) {
        assertRedacted("Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdef", "eyJhbGciOi", "Bearer");
        assertRedacted("x-goog-api-key: AIzaSyDummyKeyValue1234567890", "AIzaSyDummy", "x-goog-api-key");
        assertRedacted("{\"api_key\": \"super_secret_value_123\"}", "super_secret_value_123", "json api_key");
        assertRedacted("{\"apiKey\": \"another_secret_456\"}", "another_secret_456", "json apiKey");
        assertRedacted("{\"client_secret\": \"oauth_secret_789\"}", "oauth_secret_789", "json client_secret");
        assertRedacted("{\"csrf_token\": \"csrf_val_123456\"}", "csrf_val_123456", "json csrf_token");
        assertRedacted("https://127.0.0.1:45158/?csrf_token=abc123def456", "abc123def456", "query csrf_token");
        assertRedacted("token=ghp_1234567890abcdefghij1234", "ghp_123456", "ghp_");
        assertRedacted("token=github_pat_11ABCDEFG0123456789abcdef", "github_pat_11", "github_pat_");
        assertRedacted("key=AKIAIOSFODNN7EXAMPLE", "AKIAIOSFODNN7EXAMPLE", "AWS AKIA");
        assertRedacted("key=pplx-1234567890abcdefghij", "pplx-123456", "pplx-");
        assertRedacted("key=r8_1234567890abcdefghij", "r8_123456", "r8_");
        assertRedacted("key=sk-ant-1234567890abcdefghij", "sk-ant-123456", "sk-ant-");

        String clean = "INFO server ready on https://127.0.0.1:45158";
        if (!clean.equals(SecretRedactor.redact(clean))) {
            throw new AssertionError("FAIL: non-secret text was modified");
        }
        System.out.println("SecretRedactorTest OK (14 assertions passed)");
    }
}
