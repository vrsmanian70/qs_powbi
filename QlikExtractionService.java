package com.migration.extraction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.migration.config.MigrationConfig;
import com.migration.model.QlikApp;
import com.migration.model.QlikDataModel;
import com.migration.model.QlikVisualization;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Service for extracting metadata from QlikSense apps using Engine API (WebSocket)
 */
public class QlikExtractionService {
    
    private static final Logger logger = LoggerFactory.getLogger(QlikExtractionService.class);
    
    private final MigrationConfig config;
    private final ObjectMapper objectMapper;
    private final AtomicInteger requestId;
    
    public QlikExtractionService(MigrationConfig config) {
        this.config = config;
        this.objectMapper = new ObjectMapper();
        this.requestId = new AtomicInteger(0);
    }
    
    /**
     * Extract all metadata from discovered apps
     */
    public void extractAllMetadata() throws Exception {
        logger.info("Starting metadata extraction...");
        // This would iterate through apps and extract metadata
    }
    
    /**
     * Extract metadata for a specific app
     */
    public QlikApp extractAppMetadata(String appId) throws Exception {
        logger.info("Extracting metadata for app: {}", appId);
        
        QlikEngineClient client = new QlikEngineClient(buildEngineUrl(appId));
        client.connect();
        
        try {
            // Open the app
            JsonNode openDocResponse = client.openDoc(appId);
            int handle = openDocResponse.get("result").get("qReturn").get("qHandle").asInt();
            
            // Get app layout
            JsonNode layoutResponse = client.getAppLayout(handle);
            
            // Extract data model
            QlikDataModel dataModel = extractDataModel(client, handle);
            
            // Extract visualizations
            List<QlikVisualization> visualizations = extractVisualizations(client, handle);
            
            // Extract load script
            String loadScript = extractLoadScript(client, handle);
            
            QlikApp app = new QlikApp();
            app.setId(appId);
            app.setDataModel(dataModel);
            app.setVisualizations(visualizations);
            app.setLoadScript(loadScript);
            
            return app;
            
        } finally {
            client.close();
        }
    }
    
    /**
     * Extract data model (tables, fields, relationships)
     */
    private QlikDataModel extractDataModel(QlikEngineClient client, int handle) throws Exception {
        logger.info("Extracting data model...");
        
        JsonNode tablesResponse = client.getTablesAndKeys(handle);
        QlikDataModel dataModel = new QlikDataModel();
        
        // Parse tables and fields
        if (tablesResponse.has("result")) {
            JsonNode result = tablesResponse.get("result");
            
            if (result.has("qtr")) {
                JsonNode tables = result.get("qtr");
                for (JsonNode table : tables) {
                    String tableName = table.get("qName").asText();
                    logger.debug("Found table: {}", tableName);
                    dataModel.addTable(tableName);
                    
                    if (table.has("qFields")) {
                        for (JsonNode field : table.get("qFields")) {
                            String fieldName = field.get("qName").asText();
                            dataModel.addField(tableName, fieldName);
                        }
                    }
                }
            }
        }
        
        return dataModel;
    }
    
    /**
     * Extract visualizations from all sheets
     */
    private List<QlikVisualization> extractVisualizations(QlikEngineClient client, int handle) throws Exception {
        logger.info("Extracting visualizations...");
        
        List<QlikVisualization> visualizations = new ArrayList<>();
        
        // Get all sheets
        JsonNode sheetsResponse = client.getAllSheets(handle);
        
        if (sheetsResponse.has("result") && sheetsResponse.get("result").has("qList")) {
            JsonNode sheets = sheetsResponse.get("result").get("qList").get("qItems");
            
            for (JsonNode sheet : sheets) {
                String sheetId = sheet.get("qInfo").get("qId").asText();
                String sheetTitle = sheet.get("qMeta").get("title").asText();
                
                logger.debug("Processing sheet: {}", sheetTitle);
                
                // Get sheet object
                JsonNode sheetObjResponse = client.getObject(handle, sheetId);
                int sheetHandle = sheetObjResponse.get("result").get("qReturn").get("qHandle").asInt();
                
                // Get child objects (visualizations)
                JsonNode layoutResponse = client.getLayout(sheetHandle);
                
                if (layoutResponse.has("result") && layoutResponse.get("result").has("qLayout")) {
                    JsonNode layout = layoutResponse.get("result").get("qLayout");
                    
                    if (layout.has("cells")) {
                        for (JsonNode cell : layout.get("cells")) {
                            QlikVisualization viz = parseVisualization(cell, sheetTitle);
                            if (viz != null) {
                                visualizations.add(viz);
                            }
                        }
                    }
                }
            }
        }
        
        logger.info("Extracted {} visualizations", visualizations.size());
        return visualizations;
    }
    
    /**
     * Parse individual visualization
     */
    private QlikVisualization parseVisualization(JsonNode cell, String sheetTitle) {
        QlikVisualization viz = new QlikVisualization();
        viz.setSheetTitle(sheetTitle);
        
        if (cell.has("name")) {
            viz.setId(cell.get("name").asText());
        }
        
        if (cell.has("type")) {
            viz.setType(cell.get("type").asText());
        }
        
        // Extract dimensions
        if (cell.has("qDef") && cell.get("qDef").has("qDimensions")) {
            for (JsonNode dim : cell.get("qDef").get("qDimensions")) {
                if (dim.has("qDef") && dim.get("qDef").has("qFieldDefs")) {
                    for (JsonNode field : dim.get("qDef").get("qFieldDefs")) {
                        viz.addDimension(field.asText());
                    }
                }
            }
        }
        
        // Extract measures
        if (cell.has("qDef") && cell.get("qDef").has("qMeasures")) {
            for (JsonNode measure : cell.get("qDef").get("qMeasures")) {
                if (measure.has("qDef") && measure.get("qDef").has("qDef")) {
                    viz.addMeasure(measure.get("qDef").get("qDef").asText());
                }
            }
        }
        
        return viz;
    }
    
    /**
     * Extract load script
     */
    private String extractLoadScript(QlikEngineClient client, int handle) throws Exception {
        logger.info("Extracting load script...");
        
        JsonNode scriptResponse = client.getScript(handle);
        
        if (scriptResponse.has("result") && scriptResponse.get("result").has("qScript")) {
            return scriptResponse.get("result").get("qScript").asText();
        }
        
        return "";
    }
    
    private String buildEngineUrl(String appId) {
        MigrationConfig.QlikSenseConfig qlikConfig = config.getQlikSense();
        String protocol = qlikConfig.isUseSSL() ? "wss" : "ws";
        String virtualProxy = qlikConfig.getVirtualProxy();
        String vp = (virtualProxy != null && !virtualProxy.isEmpty()) ? "/" + virtualProxy : "";
        
        return String.format("%s://%s:%d%s/app/%s",
                protocol,
                qlikConfig.getServerUrl(),
                qlikConfig.getPort(),
                vp,
                appId);
    }
    
    /**
     * WebSocket client for QlikSense Engine API
     */
    private class QlikEngineClient {
        private final WebSocketClient wsClient;
        private final CompletableFuture<String> responseFuture;
        
        public QlikEngineClient(String url) throws Exception {
            responseFuture = new CompletableFuture<>();
            
            wsClient = new WebSocketClient(new URI(url)) {
                @Override
                public void onOpen(ServerHandshake handshake) {
                    logger.debug("WebSocket connection opened");
                }
                
                @Override
                public void onMessage(String message) {
                    logger.debug("Received: {}", message);
                    responseFuture.complete(message);
                }
                
                @Override
                public void onClose(int code, String reason, boolean remote) {
                    logger.debug("WebSocket connection closed: {}", reason);
                }
                
                @Override
                public void onError(Exception ex) {
                    logger.error("WebSocket error", ex);
                    responseFuture.completeExceptionally(ex);
                }
            };
        }
        
        public void connect() throws Exception {
            wsClient.connectBlocking();
        }
        
        public void close() throws Exception {
            wsClient.closeBlocking();
        }
        
        public JsonNode openDoc(String appId) throws Exception {
            ObjectNode request = objectMapper.createObjectNode();
            request.put("handle", -1);
            request.put("method", "OpenDoc");
            request.put("params", objectMapper.createObjectNode().put("qDocName", appId));
            request.put("id", requestId.incrementAndGet());
            
            return sendRequest(request);
        }
        
        public JsonNode getAppLayout(int handle) throws Exception {
            ObjectNode request = objectMapper.createObjectNode();
            request.put("handle", handle);
            request.put("method", "GetAppLayout");
            request.put("params", objectMapper.createObjectNode());
            request.put("id", requestId.incrementAndGet());
            
            return sendRequest(request);
        }
        
        public JsonNode getTablesAndKeys(int handle) throws Exception {
            ObjectNode request = objectMapper.createObjectNode();
            request.put("handle", handle);
            request.put("method", "GetTablesAndKeys");
            request.put("params", objectMapper.createObjectNode());
            request.put("id", requestId.incrementAndGet());
            
            return sendRequest(request);
        }
        
        public JsonNode getAllSheets(int handle) throws Exception {
            ObjectNode request = objectMapper.createObjectNode();
            request.put("handle", handle);
            request.put("method", "GetObjects");
            ObjectNode params = objectMapper.createObjectNode();
            params.put("qOptions", objectMapper.createObjectNode().put("qTypes", objectMapper.createArrayNode().add("sheet")));
            request.set("params", params);
            request.put("id", requestId.incrementAndGet());
            
            return sendRequest(request);
        }
        
        public JsonNode getObject(int handle, String objectId) throws Exception {
            ObjectNode request = objectMapper.createObjectNode();
            request.put("handle", handle);
            request.put("method", "GetObject");
            request.put("params", objectMapper.createObjectNode().put("qId", objectId));
            request.put("id", requestId.incrementAndGet());
            
            return sendRequest(request);
        }
        
        public JsonNode getLayout(int handle) throws Exception {
            ObjectNode request = objectMapper.createObjectNode();
            request.put("handle", handle);
            request.put("method", "GetLayout");
            request.put("params", objectMapper.createObjectNode());
            request.put("id", requestId.incrementAndGet());
            
            return sendRequest(request);
        }
        
        public JsonNode getScript(int handle) throws Exception {
            ObjectNode request = objectMapper.createObjectNode();
            request.put("handle", handle);
            request.put("method", "GetScript");
            request.put("params", objectMapper.createObjectNode());
            request.put("id", requestId.incrementAndGet());
            
            return sendRequest(request);
        }
        
        private JsonNode sendRequest(ObjectNode request) throws Exception {
            String requestStr = objectMapper.writeValueAsString(request);
            logger.debug("Sending: {}", requestStr);
            
            CompletableFuture<String> future = new CompletableFuture<>();
            wsClient.send(requestStr);
            
            String response = future.get();
            return objectMapper.readTree(response);
        }
    }
}
