package com.zhoubyte.docling;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhoubyte.config.DoclingConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Component
@Slf4j
public class DoclingRestClient {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final DoclingConfig doclingConfig;

    public DoclingRestClient(DoclingConfig doclingConfig) {
        httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(doclingConfig.getConnectTimeout()))
                .version(HttpClient.Version.HTTP_1_1) // docling-serve(uvicorn)不支持h2c升级，收到HTTP/2协商请求会返回400
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        objectMapper = new ObjectMapper();
        this.doclingConfig = doclingConfig;
    }


    public ConvertDocumentResponse doPostRequest(String url, Map<String, String> headers, ConvertDocumentRequest request) throws Exception {
        if(request != null && request.getOptions() == null) {
            request.setOptions(doclingConfig.getOptions());
        }
        String requestBody = objectMapper.writeValueAsString(request);
        log.debug("DoclingRestClient.doPostRequest = {}", requestBody);

        HttpRequest.Builder postBuilder = HttpRequest.newBuilder()
                .uri(URI.create(doclingConfig.getUrl() + url))
                .timeout(Duration.ofSeconds(doclingConfig.getRequestTimeout()))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody));
        if(!headers.isEmpty()) {
            headers.forEach(postBuilder::header);
        }

        HttpResponse<String> response = httpClient.send(postBuilder.build(), HttpResponse.BodyHandlers.ofString());
        if(response.statusCode() != 200) {
            log.error("DoclingRestClient.response = {}", response.body());
            return null;
        }
        return objectMapper.readValue(response.body(), ConvertDocumentResponse.class);
    }




}
