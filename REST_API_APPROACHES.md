# Alternative Extraction Approaches (Without WebSocket)

## Overview
Since WebSocket (Engine API) is not available, here are three alternative approaches to extract QlikSense metadata using only REST APIs:

## Approach 1: QRS API + App Export (.qvf parsing)

### Pros:
- No WebSocket required
- Complete app data available
- Official Qlik export mechanism

### Cons:
- Requires parsing QVF files (ZIP format)
- More complex file handling
- Need to clean up temporary files

### Implementation:
```java
// 1. Export app via QRS API
POST /qrs/app/{id}/export

// 2. Download .qvf file
GET /tempcontent/{ticket}/app.qvf

// 3. Extract ZIP contents:
//    - loadscript.txt: Load script
//    - app.xml: Data model
//    - *.json: Object definitions (charts, sheets)

// 4. Parse extracted files for metadata
```

## Approach 2: QRS API Only (Limited Metadata)

### Pros:
- Simple HTTP calls only
- No file parsing needed
- Fast extraction

### Cons:
- Limited detail on visualizations
- No access to expressions/formulas
- Missing data model details

### Available Endpoints:

```bash
# Get app list
GET /qrs/app/full

# Get app details
GET /qrs/app/{id}

# Get app objects (sheets, visualizations)
GET /qrs/app/object/full?filter=app.id eq {appId}

# Get data connections
GET /qrs/dataconnection?filter=app.id eq {appId}

# Get custom properties
GET /qrs/custompropertydefinition

# Get app dimensions (master items)
GET /qrs/dimension/full?filter=app.id eq {appId}

# Get app measures (master items)
GET /qrs/measure/full?filter=app.id eq {appId}

# Get bookmarks
GET /qrs/bookmark/full?filter=app.id eq {appId}

# Get variables
GET /qrs/variable/full?filter=app.id eq {appId}
```

### What You Get:
- App metadata (name, owner, dates)
- Object IDs and names
- Master dimensions and measures
- Data connection strings
- Variables

### What You Don't Get:
- Chart-specific expressions
- Visualization properties (colors, formatting)
- Detailed data model (tables, fields, relationships)
- Complete load script

## Approach 3: Qlik Sense Repository Database (Direct)

### Pros:
- Complete metadata available
- Fast queries
- No API limits

### Cons:
- Requires database access
- Not officially supported
- Schema may change
- Read-only recommended

### Implementation:
```sql
-- Connect to Qlik Sense Repository database (PostgreSQL)
-- Default: localhost:4432, database: QSR

-- Get apps
SELECT * FROM public.apps;

-- Get app objects
SELECT * FROM public.app_objects WHERE app_id = '{appId}';

-- Get load script
SELECT script FROM public.apps WHERE id = '{appId}';

-- Get data connections
SELECT * FROM public.data_connections WHERE app_id = '{appId}';
```

## Recommended Hybrid Approach

Combine multiple methods for best results:

### Phase 1: Use QRS API for Discovery
```java
// Get all apps and basic metadata
List<QlikApp> apps = qrsApi.getApps();

// Get master dimensions and measures
List<Dimension> dimensions = qrsApi.getDimensions(appId);
List<Measure> measures = qrsApi.getMeasures(appId);

// Get variables
List<Variable> variables = qrsApi.getVariables(appId);
```

### Phase 2: Export App for Detailed Data
```java
// Export and parse .qvf file
File qvfFile = qrsApi.exportApp(appId);
AppMetadata metadata = parseQvfFile(qvfFile);

// Extract:
// - Complete load script
// - Data model (tables, fields)
// - Visualization definitions
// - Expressions and formulas
```

### Phase 3: Enrich with Additional QRS Calls
```java
// Get object-specific details
for (ObjectId objId : app.getObjectIds()) {
    ObjectDetails details = qrsApi.getObject(objId);
    // Process object details
}
```

## Code Example: Master Items Extraction

```java
/**
 * Extract master dimensions and measures using QRS API
 */
public class MasterItemsExtractor {
    
    public List<MasterDimension> extractDimensions(String appId) throws Exception {
        String endpoint = qrsBaseUrl + "/dimension/full?filter=app.id eq " + appId;
        
        try (CloseableHttpClient client = HttpClients.createDefault()) {
            HttpGet request = new HttpGet(endpoint);
            addAuthHeaders(request);
            
            try (CloseableHttpResponse response = client.execute(request)) {
                String json = EntityUtils.toString(response.getEntity());
                JsonNode dimensions = objectMapper.readTree(json);
                
                List<MasterDimension> result = new ArrayList<>();
                for (JsonNode dim : dimensions) {
                    MasterDimension md = new MasterDimension();
                    md.setId(dim.get("id").asText());
                    md.setName(dim.get("name").asText());
                    
                    // Get the dimension definition
                    if (dim.has("qDim")) {
                        JsonNode qDim = dim.get("qDim");
                        if (qDim.has("qFieldDefs")) {
                            JsonNode fieldDefs = qDim.get("qFieldDefs");
                            if (fieldDefs.isArray() && fieldDefs.size() > 0) {
                                md.setFieldDefinition(fieldDefs.get(0).asText());
                            }
                        }
                    }
                    
                    result.add(md);
                }
                
                return result;
            }
        }
    }
    
    public List<MasterMeasure> extractMeasures(String appId) throws Exception {
        String endpoint = qrsBaseUrl + "/measure/full?filter=app.id eq " + appId;
        
        try (CloseableHttpClient client = HttpClients.createDefault()) {
            HttpGet request = new HttpGet(endpoint);
            addAuthHeaders(request);
            
            try (CloseableHttpResponse response = client.execute(request)) {
                String json = EntityUtils.toString(response.getEntity());
                JsonNode measures = objectMapper.readTree(json);
                
                List<MasterMeasure> result = new ArrayList<>();
                for (JsonNode measure : measures) {
                    MasterMeasure mm = new MasterMeasure();
                    mm.setId(measure.get("id").asText());
                    mm.setName(measure.get("name").asText());
                    
                    // Get the measure expression
                    if (measure.has("qMeasure")) {
                        JsonNode qMeasure = measure.get("qMeasure");
                        if (qMeasure.has("qDef")) {
                            mm.setExpression(qMeasure.get("qDef").asText());
                        }
                    }
                    
                    result.add(mm);
                }
                
                return result;
            }
        }
    }
}
```

## QVF File Structure

When you export a .qvf file, it contains:

```
app.qvf (ZIP file)
├── app.xml                  # App metadata and data model
├── loadscript.txt          # Complete load script
├── connections.xml         # Data connections
├── variables.xml           # Variables
├── {objectId}.json         # Individual object definitions
├── thumbnail.png           # App thumbnail
└── metadata/
    └── ...
```

## Parsing QVF Example

```java
public class QvfParser {
    
    public AppContent parseQvf(File qvfFile) throws Exception {
        AppContent content = new AppContent();
        Path tempDir = Files.createTempDirectory("qvf_");
        
        try {
            // Extract ZIP
            unzip(qvfFile, tempDir);
            
            // Read load script
            File scriptFile = new File(tempDir.toFile(), "loadscript.txt");
            if (scriptFile.exists()) {
                content.setLoadScript(Files.readString(scriptFile.toPath()));
            }
            
            // Parse app.xml for data model
            File appXml = new File(tempDir.toFile(), "app.xml");
            if (appXml.exists()) {
                content.setDataModel(parseAppXml(appXml));
            }
            
            // Parse object JSON files
            File[] jsonFiles = tempDir.toFile().listFiles(
                (dir, name) -> name.endsWith(".json")
            );
            
            if (jsonFiles != null) {
                for (File jsonFile : jsonFiles) {
                    AppObject obj = parseObjectJson(jsonFile);
                    content.addObject(obj);
                }
            }
            
            return content;
            
        } finally {
            // Cleanup
            deleteDirectory(tempDir.toFile());
        }
    }
    
    private AppObject parseObjectJson(File jsonFile) throws Exception {
        JsonNode root = objectMapper.readTree(jsonFile);
        AppObject obj = new AppObject();
        
        // Parse based on object type
        if (root.has("qProperty")) {
            JsonNode prop = root.get("qProperty");
            
            // Get visualization type
            if (prop.has("visualization")) {
                obj.setType(prop.get("visualization").asText());
            }
            
            // Get dimensions and measures from HyperCube
            if (prop.has("qHyperCubeDef")) {
                JsonNode hc = prop.get("qHyperCubeDef");
                
                // Dimensions
                if (hc.has("qDimensions")) {
                    for (JsonNode dim : hc.get("qDimensions")) {
                        if (dim.has("qDef")) {
                            obj.addDimension(dim.get("qDef").asText());
                        }
                    }
                }
                
                // Measures
                if (hc.has("qMeasures")) {
                    for (JsonNode meas : hc.get("qMeasures")) {
                        if (meas.has("qDef") && meas.get("qDef").has("qDef")) {
                            obj.addMeasure(meas.get("qDef").get("qDef").asText());
                        }
                    }
                }
            }
        }
        
        return obj;
    }
}
```

## Comparison Matrix

| Feature | QRS API Only | QRS + Export | Repository DB |
|---------|-------------|--------------|---------------|
| App Metadata | ✅ Full | ✅ Full | ✅ Full |
| Load Script | ❌ No | ✅ Full | ✅ Full |
| Data Model | ⚠️ Limited | ✅ Full | ✅ Full |
| Visualizations | ⚠️ IDs only | ✅ Full | ✅ Full |
| Expressions | ⚠️ Master items only | ✅ All | ✅ All |
| Complexity | 🟢 Simple | 🟡 Medium | 🔴 Complex |
| Setup Required | 🟢 API only | 🟢 API only | 🔴 DB access |
| Performance | 🟢 Fast | 🟡 Medium | 🟢 Very Fast |
| Official Support | ✅ Yes | ✅ Yes | ❌ No |

## Recommendation

**Use Approach 1 (QRS API + App Export)** for your migration:

1. **Why**: Provides complete metadata without WebSocket
2. **How**: Export apps as .qvf, parse ZIP contents
3. **Benefit**: Official API, complete data, no DB access needed

This is the most practical approach that balances completeness with simplicity.
