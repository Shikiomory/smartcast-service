package com.sbertech.app.search;

import com.sbertech.app.search.CatalogSearchRepository.IndexChange;
import com.sbertech.core.dto.CatalogSearchPage.Item;
import com.sbertech.core.dto.CatalogSearchPage.Type;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
class ElasticsearchCatalogIndex {
    private static final MediaType NDJSON = MediaType.parseMediaType("application/x-ndjson");
    private static final String DEFINITION = """
            {
              "settings": { "number_of_shards": 1, "number_of_replicas": 0 },
              "mappings": {
                "dynamic": "strict",
                "properties": {
                  "type": { "type": "keyword" },
                  "id": { "type": "long" },
                  "name": { "type": "text", "index_prefixes": {} }
                }
              }
            }
            """;

    private final String indexPath;
    private final String readAliasPath;
    private final RestClient client;
    private final JsonMapper json = JsonMapper.builder().build();

    ElasticsearchCatalogIndex(@Value("${search.elasticsearch-url}") String url,
                              @Value("${search.index:smartcast-catalog-v1}") String indexName) {
        if (!indexName.matches("[a-z0-9][a-z0-9_-]{0,127}")) {
            throw new IllegalArgumentException("Invalid Elasticsearch catalog index name");
        }
        indexPath = "/" + indexName;
        readAliasPath = indexPath + "-ready";
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().baseUrl(url).requestFactory(requestFactory).build();
    }

    String uuid() {
        try {
            var response = client.get().uri(indexPath + "/_settings/index.uuid").retrieve().body(JsonNode.class);
            var uuid = response == null ? null : response.path(indexPath.substring(1))
                    .path("settings").path("index").path("uuid");
            if (uuid == null || !uuid.isString()) {
                throw new RestClientException("Elasticsearch did not return the catalog index UUID");
            }
            return uuid.asString();
        } catch (HttpClientErrorException.NotFound ex) {
            return null;
        }
    }

    boolean isReady() {
        try {
            client.head().uri(indexPath + "/_alias" + readAliasPath).retrieve().toBodilessEntity();
            return true;
        } catch (HttpClientErrorException.NotFound ex) {
            return false;
        }
    }

    void publish() {
        client.put().uri(indexPath + "/_alias" + readAliasPath).retrieve().toBodilessEntity();
    }

    void create() {
        try {
            client.put().uri(indexPath).contentType(MediaType.APPLICATION_JSON).body(DEFINITION)
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.BadRequest ex) {
            if (!"resource_already_exists_exception".equals(json.readTree(ex.getResponseBodyAsString())
                    .path("error").path("type").asString())) {
                throw ex;
            }
        }
    }

    void apply(List<IndexChange> changes) {
        StringBuilder payload = new StringBuilder();
        for (IndexChange change : changes) {
            String documentId = change.type() + ":" + change.id();
            String action = change.name() == null ? "delete" : "index";
            payload.append(json.writeValueAsString(Map.of(action, Map.of("_id", documentId)))).append('\n');
            if (change.name() != null) {
                payload.append(json.writeValueAsString(new Item(change.type(), change.id(), change.name()))).append('\n');
            }
        }
        JsonNode response = client.post().uri(indexPath + "/_bulk?refresh=wait_for").contentType(NDJSON)
                .body(payload.toString().getBytes(StandardCharsets.UTF_8)).retrieve().body(JsonNode.class);
        if (response == null || !response.path("errors").isBoolean()) {
            throw new RestClientException("Invalid Elasticsearch bulk response");
        }
        if (response.path("errors").asBoolean()) {
            throw new RestClientException("Elasticsearch rejected one or more catalog changes");
        }
    }

    Hits search(String query, Type type, int offset, int size) {
        var required = Map.of("match_bool_prefix", Map.of("name", Map.of("query", query, "operator", "and")));
        var preferred = Map.of("match_phrase", Map.of("name", Map.of("query", query, "boost", 2)));
        var filters = type == null ? List.of() : List.of(Map.of("term", Map.of("type", type.name())));
        var body = Map.of(
                "from", offset,
                "size", size,
                "track_total_hits", true,
                "timeout", "3s",
                "query", Map.of("bool", Map.of("must", required, "should", preferred, "filter", filters)),
                "sort", List.of(Map.of("_score", "desc"), Map.of("type", "asc"), Map.of("id", "asc")));
        JsonNode response = client.post().uri(readAliasPath + "/_search?allow_partial_search_results=false")
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
        if (response == null || response.path("timed_out").asBoolean()) {
            throw new RestClientException("Elasticsearch did not complete the catalog search");
        }
        JsonNode hits = response.path("hits");
        if (!hits.path("hits").isArray() || !hits.path("total").path("value").isIntegralNumber()) {
            throw new RestClientException("Invalid Elasticsearch search response");
        }
        List<Item> items = new ArrayList<>();
        for (JsonNode hit : hits.path("hits")) {
            items.add(json.treeToValue(hit.path("_source"), Item.class));
        }
        return new Hits(items, hits.path("total").path("value").asLong());
    }

    record Hits(List<Item> items, long total) {}
}
