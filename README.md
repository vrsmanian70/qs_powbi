# QlikSense to Power BI Migration Accelerator

A Java-based tool for automated migration of QlikSense applications to Microsoft Power BI.

## Features

- **Discovery**: Automatically discover and catalog all QlikSense applications
- **Extraction**: Extract metadata, data models, visualizations, and load scripts
- **Analysis**: Analyze migration complexity and generate readiness reports
- **Transformation**: Convert QlikSense expressions to DAX and map visualizations
- **Migration**: Automated deployment to Power BI Service
- **Reporting**: Comprehensive migration reports and documentation

## Prerequisites

- Java 11 or higher
- Maven 3.6+
- Access to QlikSense Server (QRS API and Engine API)
- Power BI Pro license or Power BI Premium
- Azure AD App Registration (for Power BI API access)

## Quick Start

### 1. Clone and Build

```bash
git clone <repository-url>
cd qlik-to-powerbi-accelerator
mvn clean package
```

### 2. Configure

Edit `config.yml` with your environment settings:

```yaml
qlikSense:
  serverUrl: "your-qlik-server.com"
  port: 4747
  auth:
    type: "header"
    headerName: "X-Qlik-User"
    headerValue: "UserDirectory=INTERNAL;UserId=admin"

powerBI:
  tenantId: "your-tenant-id"
  clientId: "your-app-id"
  clientSecret: "your-secret"
  workspaceId: "your-workspace-id"
```

### 3. Run Migration

```bash
# Full migration pipeline
java -jar target/qlik-to-powerbi-accelerator-1.0.0.jar --mode full

# Or run individual phases
java -jar target/qlik-to-powerbi-accelerator-1.0.0.jar --mode discover
java -jar target/qlik-to-powerbi-accelerator-1.0.0.jar --mode extract
java -jar target/qlik-to-powerbi-accelerator-1.0.0.jar --mode analyze
java -jar target/qlik-to-powerbi-accelerator-1.0.0.jar --mode transform
java -jar target/qlik-to-powerbi-accelerator-1.0.0.jar --mode migrate
```

## Project Structure

```
qlik-to-powerbi-accelerator/
├── src/main/java/com/migration/
│   ├── MigrationAccelerator.java       # Main entry point
│   ├── config/
│   │   └── MigrationConfig.java        # Configuration management
│   ├── discovery/
│   │   └── QlikDiscoveryService.java   # QlikSense discovery
│   ├── extraction/
│   │   └── QlikExtractionService.java  # Metadata extraction
│   ├── analysis/
│   │   └── AnalysisService.java        # Complexity analysis
│   ├── transformation/
│   │   ├── TransformationService.java  # Orchestration
│   │   ├── ExpressionConverter.java    # QlikSense to DAX
│   │   └── VisualizationMapper.java    # Visual mapping
│   ├── migration/
│   │   └── PowerBIMigrationService.java # Power BI deployment
│   ├── model/
│   │   ├── QlikApp.java                # Domain models
│   │   └── PowerBIReport.java
│   └── reporting/
│       └── ReportGenerator.java        # Report generation
├── config.yml                          # Configuration file
├── pom.xml                            # Maven dependencies
└── README.md                          # This file
```

## Configuration Guide

### QlikSense Authentication

**Header Authentication:**
```yaml
auth:
  type: "header"
  headerName: "X-Qlik-User"
  headerValue: "UserDirectory=DOMAIN;UserId=username"
```

**Certificate Authentication:**
```yaml
auth:
  type: "certificate"
  certificatePath: "/path/to/client.pfx"
  certificatePassword: "password"
```

### Power BI Setup

1. **Register Azure AD Application:**
   - Go to Azure Portal > Azure Active Directory > App Registrations
   - Click "New registration"
   - Add API permissions: Power BI Service > Delegated/Application permissions
   - Generate client secret

2. **Configure Workspace:**
   - Create a Power BI workspace
   - Add service principal as workspace admin
   - Copy workspace ID from URL

## Usage Examples

### Discover All Apps

```java
QlikDiscoveryService discovery = new QlikDiscoveryService(config);
List<QlikApp> apps = discovery.discoverAllApps();
```

### Extract Metadata

```java
QlikExtractionService extraction = new QlikExtractionService(config);
QlikApp appData = extraction.extractAppMetadata(appId);
```

### Convert Expression

```java
ExpressionConverter converter = new ExpressionConverter();
String qlikExpr = "Sum({<Year={2023}>} Sales)";
String daxExpr = converter.convertToDax(qlikExpr, "Sales");
// Result: CALCULATE(SUM(Sales[Amount]), Year[Year] = 2023)
```

## Migration Phases

### Phase 1: Discovery
- Connect to QlikSense QRS API
- List all applications, streams, and data connections
- Generate inventory report

### Phase 2: Extraction
- Connect to QlikSense Engine API
- Extract data models (tables, fields, relationships)
- Extract visualizations (charts, filters, KPIs)
- Extract load scripts and expressions

### Phase 3: Analysis
- Calculate migration complexity scores
- Identify unsupported features
- Generate mapping documentation
- Create migration roadmap

### Phase 4: Transformation
- Convert QlikSense expressions to DAX
- Map visualizations to Power BI equivalents
- Transform data models for Power BI
- Generate Power BI artifacts

### Phase 5: Migration
- Create Power BI datasets
- Build Power BI reports
- Deploy to Power BI Service
- Configure refresh schedules

## Expression Conversion Examples

| QlikSense | Power BI DAX |
|-----------|--------------|
| `Sum(Sales)` | `SUM(Sales[Amount])` |
| `Count(DISTINCT Customer)` | `DISTINCTCOUNT(Customer[ID])` |
| `Sum({<Year={2023}>} Sales)` | `CALCULATE(SUM(Sales[Amount]), Year[Year]=2023)` |
| `Sum(Sales)/Sum(TOTAL Sales)` | `DIVIDE(SUM(Sales[Amount]), CALCULATE(SUM(Sales[Amount]), ALL(Sales)))` |
| `If(Sales>1000,'High','Low')` | `IF(Sales[Amount]>1000,"High","Low")` |

## Visualization Mapping

| QlikSense | Power BI | Complexity |
|-----------|----------|------------|
| Bar Chart | Bar Chart | Low |
| Line Chart | Line Chart | Low |
| Pie Chart | Pie/Donut Chart | Low |
| Table | Table Visual | Medium |
| Pivot Table | Matrix Visual | Medium |
| KPI | Card/KPI Visual | Low |
| Filter Pane | Slicer | Low |
| Combo Chart | Combo Chart | Medium |
| Scatter Plot | Scatter Chart | Medium |
| Map | Map Visual | High |

## Troubleshooting

### Connection Issues

**QlikSense Connection Failed:**
- Verify server URL and port
- Check firewall rules
- Validate authentication credentials
- Test QRS API: `https://server:4242/qrs/about`

**Power BI Authentication Failed:**
- Verify tenant ID, client ID, and secret
- Check API permissions in Azure AD
- Ensure service principal has workspace access

### Migration Issues

**Expression Conversion Errors:**
- Check logs for unsupported functions
- Review mapping documentation
- Manually adjust complex expressions

**Data Model Issues:**
- Verify relationships are correct
- Check for circular dependencies
- Ensure proper cardinality

## Performance Optimization

- Use `batchSize` to control parallel processing
- Adjust `threadPoolSize` based on available resources
- Enable incremental refresh in Power BI for large datasets
- Use DirectQuery for real-time data

## Best Practices

1. **Start Small**: Begin with a pilot app to test the process
2. **Document Changes**: Track all transformations and customizations
3. **Validate Data**: Always compare source and target data
4. **User Training**: Prepare users for Power BI interface
5. **Iterative Approach**: Migrate in phases, not all at once

## Known Limitations

- Complex set analysis may require manual refinement
- Custom extensions need to be rebuilt in Power BI
- Some visualization types don't have direct equivalents
- NPrinting reports require separate migration
- Section Access converts to Row-Level Security (may need adjustment)

## Contributing

Contributions are welcome! Please:
1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Submit a pull request

## Support

For issues and questions:
- Check documentation at `/docs`
- Review migration logs in `/output/logs`
- Contact support team

## License

[Your License Here]

## Version History

### 1.0.0 (Current)
- Initial release
- Discovery and extraction modules
- Basic expression conversion
- Report generation

## Roadmap

- [ ] Enhanced expression parser
- [ ] Machine learning for visual mapping
- [ ] NPrinting migration support
- [ ] Automated testing framework
- [ ] Web-based UI
- [ ] Multi-tenancy support
