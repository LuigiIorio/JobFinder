package io.github.luigiiorio.jobfinder.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;

import io.github.luigiiorio.jobfinder.account.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpRequestResponseHolder;

/** The database is down, and the visitor is logged in. */
class AccountSessionTest {

    private final AccountService accounts = mock();
    private final AccountSession session = new AccountSession(accounts, Duration.ofDays(30));

    @Test
    void onlyThePagesThatDoNotNeedItOpen() {
        when(accounts.visit(anyLong(), any())).thenThrow(new DataAccessResourceFailureException("The database is down"));

        for (String page : new String[]{"/how-jobfinder-works", "/contact", "/privacy", "/feedback"}) {
            assertThat(open(page).getAuthentication()).isNull();
        }
        assertThatThrownBy(() -> open("/my-jobs")).isInstanceOf(DataAccessResourceFailureException.class);
    }

    @SuppressWarnings("deprecation")
    private SecurityContext open(String page) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", page);
        request.getSession().setAttribute("accountId", 1L);
        return session.loadContext(new HttpRequestResponseHolder(request, null));
    }
}
