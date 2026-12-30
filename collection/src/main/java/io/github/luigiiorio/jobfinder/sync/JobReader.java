package io.github.luigiiorio.jobfinder.sync;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the answer of a job board one job at a time, and keeps the long text only of the jobs that need it. The biggest companies
 * have thousands of jobs and 55 MB of text, and almost none of them is for a developer: all together they filled the memory.
 */
final class JobReader {

    private static final JsonMapper JSON = JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    private JobReader() {
    }

    /**
     * @param listName   the field with the list of the jobs, null if the answer is the list itself
     * @param toPosting  null for a job to leave out
     * @param textNeeded from the title: false if the description can be thrown away
     * @throws IllegalStateException there is no list in the answer. It is not an empty list: that one closes the jobs we have
     */
    static <J> List<FetchedPosting> read(RestClient client, String address, String board, String listName, Class<J> job,
                                         Function<J, FetchedPosting> toPosting, Predicate<String> textNeeded) {
        return client.get().uri(address, board).exchange((request, response) -> {
            if (response.getStatusCode().isError()) {
                throw response.createException();
            }
            return read(response.getBody(), board, listName, job, toPosting, textNeeded);
        });
    }

    private static <J> List<FetchedPosting> read(InputStream answer, String board, String listName, Class<J> job,
                                                 Function<J, FetchedPosting> toPosting, Predicate<String> textNeeded) throws IOException {
        try (JsonParser parser = JSON.createParser(answer)) {
            if (!goToList(parser, listName)) {
                throw new IllegalStateException("No list of jobs in the answer about " + board);
            }
            List<FetchedPosting> postings = new ArrayList<>();
            while (parser.nextToken() != JsonToken.END_ARRAY) { // an answer cut in the middle is an error, not a short list
                FetchedPosting posting = toPosting.apply(JSON.readValue(parser, job));
                if (posting != null) {
                    postings.add(textNeeded.test(posting.title()) ? posting : posting.withoutText());
                }
            }
            return postings;
        } catch (JacksonException e) {
            throw new RestClientException("The list of jobs cannot be read: " + e.getOriginalMessage(), e);
        }
    }

    private static boolean goToList(JsonParser parser, String listName) {
        JsonToken first = parser.nextToken();
        if (listName == null || first != JsonToken.START_OBJECT) {
            return listName == null && first == JsonToken.START_ARRAY;
        }
        while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
            boolean found = listName.equals(parser.currentName());
            JsonToken value = parser.nextToken();
            if (found) {
                return value == JsonToken.START_ARRAY;
            }
            parser.skipChildren();
        }
        return false;
    }
}
