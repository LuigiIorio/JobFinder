package io.github.luigiiorio.jobfinder.account;

/** Where a user can log in. */
public enum LoginProvider {

    GOOGLE("Google"), GITHUB("GitHub");

    private final String label;

    LoginProvider(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
