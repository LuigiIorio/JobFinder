package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import io.github.luigiiorio.jobfinder.posting.JobPosting;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Title and company of some postings, asked by number. The site knows the marked jobs only by number, and this is the only
 * place where it asks who they are: when the ads move to another service, only this changes.
 */
interface PostingNames extends Repository<JobPosting, Long> {

    record PostingName(Long id, String title, String company, String url, Instant closedAt) {

        /** Two ads of the same company with the same title are probably the same job. */
        String sameJob() {
            return (company + "\n" + title.strip()).toLowerCase(Locale.ROOT);
        }
    }

    @Query("""
            select new io.github.luigiiorio.jobfinder.results.PostingNames$PostingName(p.id, p.title, c.name, p.url, p.closedAt)
            from JobPosting p join p.company c
            where p.id in :ids
            """)
    List<PostingName> findNames(Collection<Long> ids);
}
