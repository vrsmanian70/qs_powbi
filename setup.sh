#!/bin/bash

# Script to create complete project directory structure

echo "Creating QlikSense to Power BI Migration Accelerator project structure..."

# Create main directories
mkdir -p src/main/java/com/migration/{config,discovery,extraction,analysis,transformation,migration,model,reporting,util}
mkdir -p src/main/resources
mkdir -p src/test/java/com/migration
mkdir -p src/test/resources
mkdir -p output/{reports,artifacts,logs}
mkdir -p docs

# Create stub service files for remaining services
echo "Creating stub service files..."

# AnalysisService.java
cat > src/main/java/com/migration/analysis/AnalysisService.java << 'EOF'
package com.migration.analysis;

import com.migration.config.MigrationConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AnalysisService {
    private static final Logger logger = LoggerFactory.getLogger(AnalysisService.class);
    private final MigrationConfig config;
    
    public AnalysisService(MigrationConfig config) {
        this.config = config;
    }
    
    public void analyzeComplexity() {
        logger.info("Analyzing migration complexity...");
        // Implementation here
    }
    
    public void generateMappingReport() {
        logger.info("Generating mapping report...");
        // Implementation here
    }
}
EOF

# TransformationService.java
cat > src/main/java/com/migration/transformation/TransformationService.java << 'EOF'
package com.migration.transformation;

import com.migration.config.MigrationConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TransformationService {
    private static final Logger logger = LoggerFactory.getLogger(TransformationService.class);
    private final MigrationConfig config;
    
    public TransformationService(MigrationConfig config) {
        this.config = config;
    }
    
    public void transformAllApps() {
        logger.info("Transforming all applications...");
        // Implementation here
    }
}
EOF

# PowerBIMigrationService.java
cat > src/main/java/com/migration/migration/PowerBIMigrationService.java << 'EOF'
package com.migration.migration;

import com.migration.config.MigrationConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PowerBIMigrationService {
    private static final Logger logger = LoggerFactory.getLogger(PowerBIMigrationService.class);
    private final MigrationConfig config;
    
    public PowerBIMigrationService(MigrationConfig config) {
        this.config = config;
    }
    
    public void migrateAllApps() {
        logger.info("Migrating applications to Power BI...");
        // Implementation here
    }
}
EOF

# ReportGenerator.java
cat > src/main/java/com/migration/reporting/ReportGenerator.java << 'EOF'
package com.migration.reporting;

import com.migration.config.MigrationConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReportGenerator {
    private static final Logger logger = LoggerFactory.getLogger(ReportGenerator.class);
    private final MigrationConfig config;
    
    public ReportGenerator(MigrationConfig config) {
        this.config = config;
    }
    
    public void generateFinalReport() {
        logger.info("Generating final migration report...");
        // Implementation here
    }
}
EOF

# Create logback configuration
cat > src/main/resources/logback.xml << 'EOF'
<?xml version="1.0" encoding="UTF-8"?>
<configuration>
    <appender name="STDOUT" class="ch.qos.logback.core.ConsoleAppender">
        <encoder>
            <pattern>%d{HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n</pattern>
        </encoder>
    </appender>
    
    <appender name="FILE" class="ch.qos.logback.core.rolling.RollingFileAppender">
        <file>output/logs/migration.log</file>
        <rollingPolicy class="ch.qos.logback.core.rolling.TimeBasedRollingPolicy">
            <fileNamePattern>output/logs/migration.%d{yyyy-MM-dd}.log</fileNamePattern>
            <maxHistory>30</maxHistory>
        </rollingPolicy>
        <encoder>
            <pattern>%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n</pattern>
        </encoder>
    </appender>
    
    <root level="INFO">
        <appender-ref ref="STDOUT" />
        <appender-ref ref="FILE" />
    </root>
</configuration>
EOF

# Create .gitignore
cat > .gitignore << 'EOF'
# Compiled class files
*.class
target/

# Log files
*.log
output/logs/

# Package files
*.jar
*.war
*.nar
*.ear
*.zip
*.tar.gz
*.rar

# IDE files
.idea/
*.iml
.vscode/
.classpath
.project
.settings/

# OS files
.DS_Store
Thumbs.db

# Configuration files with secrets
config.yml

# Database files
*.db
*.h2.db

# Output files
output/

# Temp files
*.tmp
*.bak
EOF

echo "Project structure created successfully!"
echo ""
echo "Next steps:"
echo "1. Update config.yml with your credentials"
echo "2. Run: mvn clean package"
echo "3. Run: java -jar target/qlik-to-powerbi-accelerator-1.0.0.jar"
