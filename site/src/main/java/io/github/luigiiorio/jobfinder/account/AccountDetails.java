package io.github.luigiiorio.jobfinder.account;

import java.util.List;

/** Everything the site knows about who a user is, for the page of the account. */
record AccountDetails(String name, String email, List<String> logins) {
}
