package io.github.luigiiorio.jobfinder.account;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface AccountIdentityRepository extends JpaRepository<AccountIdentity, Long> {

    Optional<AccountIdentity> findByProviderAndSubject(LoginProvider provider, String subject);

    List<AccountIdentity> findByAccountIdOrderByProvider(Long accountId);
}
