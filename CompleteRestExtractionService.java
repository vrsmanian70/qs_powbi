package com.migration.extraction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.migration.config.MigrationConfig;
import com.migration.model.*;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Complete REST-only extraction service
 * Uses QRS API and app export - NO WEBSOCKET
 */
public class CompleteRestExtractionService {
    
    private static final Logger logger = LoggerFactory.getLogger(CompleteRestExtractionService.class);
    
    private final MigrationConfig config;
    private final ObjectMapper objectMapper;
    private final String qrsBaseUrl;
    private final String exportBaseUrl;
    private final String xrfKey;
    
    public CompleteRestExtractionService(MigrationConfig config) {
        this.config = config;
        this.objectMapper = new ObjectMapper();
        this.qrsBaseUrl = buildQrsBaseUrl();
        this.exportBaseUrl = buildExportBaseUrl();
        this.xrfKey = generateXrfKey();
    }
    
    private String buildQrsBaseUrl() {
        MigrationConfig.QlikSenseConfig qlikConfig = config.getQlikSense();
        String protocol = qlikConfig.isUseSSL() ? "https" : "http";
        String virtualProxy = qlikConfig.getVirtualProxy();
        String vp = (virtualProxy != null && !virtualProxy.isEmpty()) ? "/" + virtualProxy : "";
        
        return String.format("%s://%s:%d%s/qrs",
                protocol,
                qlikConfig.getServerUrl(),
                qlikConfig.getPort(),
                vp);
    }
    
    private String buildExportBaseUrl() {
        MigrationConfig.QlikSenseConfig qlikConfig = config.getQlikSense();
        String protocol = qlikConfig.isUseSSL() ? "https" : "http";
        
        return String.format("%s://%s:%d",
                protocol,
                qlikConfig.getServerUrl(),
                qlikConfig.getPort());
    }
    
    /**
     * MAIN EXTRACTION METHOD
     * Extracts complete metadata using only REST APIs
     */
    public CompleteAppMetadata extractCompleteMetadata(String appId) throws Exception {
        logger.info("=== Starting Complete REST Extraction for App: {} ===", appId);
        
        CompleteAppMetadata metadata = new CompleteAppMetadata();
        metadata.setAppId(appId);
        
        // Step 1: Get app basic info
        logger.info("Step 1: Getting app basic information");
        JsonNode appInfo = getAppInfo(appId);
        metadata.setBasicInfo(parseBasicInfo(appInfo));
        
        // Step 2: Get master dimensions
        logger.info("Step 2: Extracting master dimensions");
        metadata.setMasterDimensions(getMasterDimensions(appId));
        
        // Step 3: Get master measures
        logger.info("Step 3: Extracting master measures");
        metadata.setMasterMeasures(getMasterMeasures(appId));
        
        // Step 4: Get variables
        logger.info("Step 4: Extracting variables");
        metadata.setVariables(getVariables(appId));
        
        // Step 5: Get data connections
        logger.info("Step 5: Extracting data connections");
        metadata.setDataConnections(getDataConnections(appId));
        
        // Step 6: Get app objects (sheets, charts, etc.)
        logger.info("Step 6: Extracting app objects");
        metadata.setAppObjects(getAppObjects(appId));
        
        // Step 7: Get bookmarks
        logger.info("Step 7: Extracting bookmarks");
        metadata.setBookmarks(getBookmarks(appId));
        
        // Step 8: Export and parse QVF for detailed metadata
        logger.info("Step 8: Exporting app and extracting detailed metadata");
        File qvfFile = exportApp(appId);
        if (qvfFile != null) {
            try {
                QvfContent qvfContent = parseQvfFile(qvfFile);
                metadata.setQvfContent(qvfContent);
            } finally {
                qvfFile.delete();
            }
        }
        
        logger.info("=== Extraction Complete ===");
        return metadata;
    }
    
    /**
     * Get app basic information
     */
    private JsonNode getAppInfo(String appId) throws Exception {
        String url = qrsBaseUrl + "/app/" + appId + "?xrfkey=" + xrfKey;
        return executeGet(url);
    }
    
    /**
     * Get master dimensions using QRS API
     */
    private List<MasterDimension> getMasterDimensions(String appId) throws Exception {
        String url = qrsBaseUrl + "/dimension/full?filter=app.id eq " + appId + "&xrfkey=" + xrfKey;
        JsonNode response = executeGet(url);
        
        List<MasterDimension> dimensions = new ArrayList<>();
        if (response.isArray()) {
            for (JsonNode dimNode : response) {
                MasterDimension dim = new MasterDimension();
                
                dim.setId(getTextValue(dimNode, "id"));
                dim.setName(getTextValue(dimNode, "name"));
                dim.setDescription(getTextValue(dimNode, "description"));
                
                // Extract field definition
                if (dimNode.has("qDim")) {
                    JsonNode qDim = dimNode.get("qDim");
                    if (qDim.has("qFieldDefs") && qDim.get("qFieldDefs").isArray()) {
                        JsonNode fieldDefs = qDim.get("qFieldDefs");
                        if (fieldDefs.size() > 0) {
                            dim.setFieldDefinition(fieldDefs.get(0).asText());
                        }
                    }
                }
                
                dimensions.add(dim);
                logger.debug("Found dimension: {}", dim.getName());
            }
        }
        
        logger.info("Extracted {} master dimensions", dimensions.size());
        return dimensions;
    }
    
    /**
     * Get master measures using QRS API
     */
    private List<MasterMeasure> getMasterMeasures(String appId) throws Exception {
        String url = qrsBaseUrl + "/measure/full?filter=app.id eq " + appId + "&xrfkey=" + xrfKey;
        JsonNode response = executeGet(url);
        
        List<MasterMeasure> measures = new ArrayList<>();
        if (response.isArray()) {
            for (JsonNode measNode : response) {
                MasterMeasure measure = new MasterMeasure();
                
                measure.setId(getTextValue(measNode, "id"));
                measure.setName(getTextValue(measNode, "name"));
                measure.setDescription(getTextValue(measNode, "description"));
                
                // Extract expression
                if (measNode.has("qMeasure")) {
                    JsonNode qMeasure = measNode.get("qMeasure");
                    if (qMeasure.has("qDef")) {
                        measure.setExpression(qMeasure.get("qDef").asText());
                    }
                }
                
                measures.add(measure);
                logger.debug("Found measure: {} = {}", measure.getName(), measure.getExpression());
            }
        }
        
        logger.info("Extracted {} master measures", measures.size());
        return measures;
    }
    
    /**
     * Get variables using QRS API
     */
    private List<AppVariable> getVariables(String appId) throws Exception {
        String url = qrsBaseUrl + "/app/variable/full?filter=app.id eq " + appId + "&xrfkey=" + xrfKey;
        JsonNode response = executeGet(url);
        
        List<AppVariable> variables = new ArrayList<>();
        if (response.isArray()) {
            for (JsonNode varNode : response) {
                AppVariable var = new AppVariable();
                
                var.setId(getTextValue(varNode, "id"));
                var.setName(getTextValue(varNode, "name"));
                var.setDefinition(getTextValue(varNode, "definition"));
                var.setComment(getTextValue(varNode, "comment"));
                
                variables.add(var);
                logger.debug("Found variable: {} = {}", var.getName(), var.getDefinition());
            }
        }
        
        logger.info("Extracted {} variables", variables.size());
        return variables;
    }
    
    /**
     * Get data connections using QRS API
     */
    private List<DataConnection> getDataConnections(String appId) throws Exception {
        String url = qrsBaseUrl + "/dataconnection/full?filter=app.id eq " + appId + "&xrfkey=" + xrfKey;
        JsonNode response = executeGet(url);
        
        List<DataConnection> connections = new ArrayList<>();
        if (response.isArray()) {
            for (JsonNode connNode : response) {
                DataConnection conn = new DataConnection();
                
                conn.setId(getTextValue(connNode, "id"));
                conn.setName(getTextValue(connNode, "name"));
                conn.setConnectionString(getTextValue(connNode, "connectionstring"));
                conn.setType(getTextValue(connNode, "type"));
                
                connections.add(conn);
                logger.debug("Found connection: {} ({})", conn.getName(), conn.getType());
            }
        }
        
        logger.info("Extracted {} data connections", connections.size());
        return connections;
    }
    
    /**
     * Get app objects (sheets, visualizations) using QRS API
     */
    private List<AppObject> getAppObjects(String appId) throws Exception {
        String url = qrsBaseUrl + "/app/object/full?filter=app.id eq " + appId + "&xrfkey=" + xrfKey;
        JsonNode response = executeGet(url);
        
        List<AppObject> objects = new ArrayList<>();
        if (response.isArray()) {
            for (JsonNode objNode : response) {
                AppObject obj = new AppObject();
                
                obj.setId(getTextValue(objNode, "id"));
                obj.setName(getTextValue(objNode, "name"));
                obj.setObjectType(getTextValue(objNode, "engineObjectType"));
                
                if (objNode.has("published")) {
                    obj.setPublished(objNode.get("published").asBoolean());
                }
                
                if (objNode.has("approved")) {
                    obj.setApproved(objNode.get("approved").asBoolean());
                }
                
                objects.add(obj);
                logger.debug("Found object: {} ({})", obj.getName(), obj.getObjectType());
            }
        }
        
        logger.info("Extracted {} app objects", objects.size());
        return objects;
    }
    
    /**
     * Get bookmarks using QRS API
     */
    private List<Bookmark> getBookmarks(String appId) throws Exception {
        String url = qrsBaseUrl + "/bookmark/full?filter=app.id eq " + appId + "&xrfkey=" + xrfKey;
        JsonNode response = executeGet(url);
        
        List<Bookmark> bookmarks = new ArrayList<>();
        if (response.isArray()) {
            for (JsonNode bmNode : response) {
                Bookmark bookmark = new Bookmark();
                
                bookmark.setId(getTextValue(bmNode, "id"));
                bookmark.setName(getTextValue(bmNode, "name"));
                bookmark.setDescription(getTextValue(bmNode, "description"));
                
                bookmarks.add(bookmark);
            }
        }
        
        logger.info("Extracted {} bookmarks", bookmarks.size());
        return bookmarks;
    }
    
    /**
     * Export app as QVF file
     */
    private File exportApp(String appId) throws Exception {
        logger.info("Exporting app {} to QVF format...", appId);
        
        String exportUrl = qrsBaseUrl + "/app/" + appId + "/export?xrfkey=" + xrfKey;
        
        try (CloseableHttpClient httpClient = createHttpClient()) {
            HttpPost request = new HttpPost(exportUrl);
            addAuthHeaders(request);
            
            try (CloseableHttpResponse response = httpClient.execute(request)) {
                int statusCode = response.getCode();
                String responseBody = EntityUtils.toString(response.getEntity());
                
                logger.debug("Export response status: {}", statusCode);
                logger.debug("Export response body: {}", responseBody);
                
                if (statusCode == 200 || statusCode == 201) {
                    JsonNode exportResult = objectMapper.readTree(responseBody);
                    
                    // Get download path
                    String downloadPath = null;
                    if (exportResult.has("downloadPath")) {
                        downloadPath = exportResult.get("downloadPath").asText();
                    }
                    
                    if (downloadPath != null) {
                        logger.info("Download path: {}", downloadPath);
                        return downloadQvfFile(downloadPath, appId);
                    } else {
                        logger.error("No download path in export response");
                    }
                } else {
                    logger.error("Export failed with status {}: {}", statusCode, responseBody);
                }
            }
        }
        
        return null;
    }
    
    /**
     * Download exported QVF file
     */
    private File downloadQvfFile(String downloadPath, String appId) throws Exception {
        String downloadUrl = exportBaseUrl + downloadPath;
        logger.info("Downloading QVF from: {}", downloadUrl);
        
        File tempFile = File.createTempFile("qlik_app_" + appId + "_", ".qvf");
        
        try (CloseableHttpClient httpClient = createHttpClient()) {
            HttpGet request = new HttpGet(downloadUrl);
            addAuthHeaders(request);
            
            try (CloseableHttpResponse response = httpClient.execute(request)) {
                if (response.getCode() == 200) {
                    try (InputStream is = response.getEntity().getContent();
                         FileOutputStream fos = new FileOutputStream(tempFile)) {
                        
                        byte[] buffer = new byte[8192];
                        int bytesRead;
                        long totalBytes = 0;
                        
                        while ((bytesRead = is.read(buffer)) != -1) {
                            fos.write(buffer, 0, bytesRead);
                            totalBytes += bytesRead;
                        }
                        
                        logger.info("Downloaded {} bytes to {}", totalBytes, tempFile.getAbsolutePath());
                        return tempFile;
                    }
                } else {
                    logger.error("Download failed with status: {}", response.getCode());
                    tempFile.delete();
                    return null;
                }
            }
        }
    }
    
    /**
     * Parse QVF file (ZIP archive) to extract load script and object definitions
     */
    private QvfContent parseQvfFile(File qvfFile) throws Exception {
        logger.info("Parsing QVF file...");
        
        QvfContent content = new QvfContent();
        File tempDir = Files.createTempDirectory("qvf_extract_").toFile();
        
        try {
            // Extract QVF (it's a ZIP file)
            extractZip(qvfFile, tempDir);
            
            // Read load script
            File scriptFile = new File(tempDir, "LoadScript.txt");
            if (!scriptFile.exists()) {
                scriptFile = new File(tempDir, "loadscript.txt");
            }
            
            if (scriptFile.exists()) {
                String loadScript = Files.readString(scriptFile.toPath());
                content.setLoadScript(loadScript);
                logger.info("Extracted load script: {} characters", loadScript.length());
            }
            
            // Parse object JSON files for detailed visualization info
            Map<String, String> objectDefinitions = new HashMap<>();
            File[] files = tempDir.listFiles();
            
            if (files != null) {
                for (File file : files) {
                    if (file.getName().endsWith(".json")) {
                        try {
                            String jsonContent = Files.readString(file.toPath());
                            objectDefinitions.put(file.getName(), jsonContent);
                            logger.debug("Extracted object definition: {}", file.getName());
                        } catch (Exception e) {
                            logger.warn("Could not parse {}: {}", file.getName(), e.getMessage());
                        }
                    }
                }
            }
            
            content.setObjectDefinitions(objectDefinitions);
            logger.info("Extracted {} object definitions", objectDefinitions.size());
            
        } finally {
            // Cleanup temp directory
            deleteDirectory(tempDir);
        }
        
        return content;
    }
    
    /**
     * Extract ZIP file
     */
    private void extractZip(File zipFile, File destDir) throws Exception {
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFile.toPath()))) {
            ZipEntry entry;
            
            while ((entry = zis.getNextEntry()) != null) {
                File newFile = new File(destDir, entry.getName());
                
                if (entry.isDirectory()) {
                    newFile.mkdirs();
                } else {
                    newFile.getParentFile().mkdirs();
                    
                    try (FileOutputStream fos = new FileOutputStream(newFile)) {
                        byte[] buffer = new byte[8192];
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            fos.write(buffer, 0, len);
                        }
                    }
                }
                
                zis.closeEntry();
            }
        }
    }
    
    /**
     * Helper method to execute GET request
     */
    private JsonNode executeGet(String url) throws Exception {
        try (CloseableHttpClient httpClient = createHttpClient()) {
            HttpGet request = new HttpGet(url);
            addAuthHeaders(request);
            
            try (CloseableHttpResponse response = httpClient.execute(request)) {
                String jsonResponse = EntityUtils.toString(response.getEntity());
                return objectMapper.readTree(jsonResponse);
            }
        }
    }
    
    /**
     * Parse basic app info
     */
    private BasicAppInfo parseBasicInfo(JsonNode appInfo) {
        BasicAppInfo info = new BasicAppInfo();
        
        info.setId(getTextValue(appInfo, "id"));
        info.setName(getTextValue(appInfo, "name"));
        info.setDescription(getTextValue(appInfo, "description"));
        info.setCreatedDate(getTextValue(appInfo, "createdDate"));
        info.setModifiedDate(getTextValue(appInfo, "modifiedDate"));
        
        if (appInfo.has("owner")) {
            JsonNode owner = appInfo.get("owner");
            if (owner.has("name")) {
                info.setOwner(owner.get("name").asText());
            }
        }
        
        if (appInfo.has("stream")) {
            JsonNode stream = appInfo.get("stream");
            if (stream.has("name")) {
                info.setStream(stream.get("name").asText());
            }
        }
        
        return info;
    }
    
    // Helper methods
    
    private String getTextValue(JsonNode node, String field) {
        return node.has(field) ? node.get(field).asText() : null;
    }
    
    private CloseableHttpClient createHttpClient() {
        return HttpClients.createDefault();
    }
    
    private void addAuthHeaders(org.apache.hc.core5.http.HttpRequest request) {
        MigrationConfig.AuthConfig auth = config.getQlikSense().getAuth();
        
        if (auth != null && "header".equalsIgnoreCase(auth.getType())) {
            if (auth.getHeaderName() != null && auth.getHeaderValue() != null) {
                request.addHeader(auth.getHeaderName(), auth.getHeaderValue());
            }
        }
        
        request.addHeader("X-Qlik-XrfKey", xrfKey);
        request.addHeader("Content-Type", "application/json");
    }
    
    private String generateXrfKey() {
        String chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder key = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            key.append(chars.charAt((int) (Math.random() * chars.length())));
        }
        return key.toString();
    }
    
    private void deleteDirectory(File directory) {
        File[] files = directory.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) {
                    deleteDirectory(file);
                } else {
                    file.delete();
                }
            }
        }
        directory.delete();
    }
}
