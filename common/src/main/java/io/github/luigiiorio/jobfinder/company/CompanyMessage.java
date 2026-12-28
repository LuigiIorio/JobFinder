package io.github.luigiiorio.jobfinder.company;

import java.time.Instant;

/**
 * How the sync of a company is going, for who shows how fresh its postings are. It goes after every sync. Like PostingMessage
 * it is a picture: receiving it twice does no harm.
 *
 * @param firstSyncedAt the postings found by this sync are not new for real. Null if no sync ever worked
 * @param lastSyncedAt  the last sync that worked: then all the open postings were on the job board. Null if none ever did
 * @param failingSince  null while the sync works
 * @param openings      on its job board at the last sync, before leaving any out. Null if never counted
 * @param switchedOffAt since when it is not synced any more, because its job board is not there. Null while it is synced
 */
public record CompanyMessage(Long id, String name, AtsType atsType, String boardSlug, Instant firstSyncedAt, Instant lastSyncedAt,
                             Instant failingSince, Instant lastFailedAt, Integer openings, Instant switchedOffAt) {
}
