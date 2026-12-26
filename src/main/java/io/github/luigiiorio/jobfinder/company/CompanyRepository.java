package io.github.luigiiorio.jobfinder.company;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    List<Company> findByAtsType(AtsType atsType);
}
