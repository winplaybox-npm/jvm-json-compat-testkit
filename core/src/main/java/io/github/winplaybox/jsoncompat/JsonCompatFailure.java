package io.github.winplaybox.jsoncompat;

import java.util.List;

/** Assertion failure carrying every diagnostic, so tests can inspect codes and paths. */
public final class JsonCompatFailure extends AssertionError {
    private static final long serialVersionUID = 1L;

    private final String contractId;
    private final transient List<Diagnostic> diagnostics;

    JsonCompatFailure(String contractId, String check, List<Diagnostic> diagnostics) {
        super(format(contractId, check, diagnostics));
        this.contractId = contractId;
        this.diagnostics = List.copyOf(diagnostics);
    }

    public String contractId() {
        return contractId;
    }

    public List<Diagnostic> diagnostics() {
        return diagnostics;
    }

    private static String format(String contractId, String check, List<Diagnostic> diagnostics) {
        StringBuilder sb = new StringBuilder();
        sb.append("JSON compatibility failure: ").append(check).append(" for contract '").append(contractId).append("' (")
                .append(diagnostics.size()).append(diagnostics.size() == 1 ? " problem)" : " problems)");
        for (Diagnostic d : diagnostics) {
            sb.append("\n  ").append(d);
        }
        return sb.toString();
    }
}
