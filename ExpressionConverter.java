package com.migration.transformation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts QlikSense expressions to Power BI DAX expressions
 */
public class ExpressionConverter {
    
    private static final Logger logger = LoggerFactory.getLogger(ExpressionConverter.class);
    
    // Mapping of QlikSense functions to DAX equivalents
    private static final Map<String, String> FUNCTION_MAP = new HashMap<>();
    
    static {
        // Aggregation functions
        FUNCTION_MAP.put("Sum", "SUM");
        FUNCTION_MAP.put("Avg", "AVERAGE");
        FUNCTION_MAP.put("Count", "COUNT");
        FUNCTION_MAP.put("Min", "MIN");
        FUNCTION_MAP.put("Max", "MAX");
        FUNCTION_MAP.put("Count\\s*\\(\\s*DISTINCT", "DISTINCTCOUNT");
        
        // String functions
        FUNCTION_MAP.put("Upper", "UPPER");
        FUNCTION_MAP.put("Lower", "LOWER");
        FUNCTION_MAP.put("Len", "LEN");
        FUNCTION_MAP.put("Left", "LEFT");
        FUNCTION_MAP.put("Right", "RIGHT");
        FUNCTION_MAP.put("Mid", "MID");
        FUNCTION_MAP.put("Trim", "TRIM");
        FUNCTION_MAP.put("SubString", "MID");
        
        // Date functions
        FUNCTION_MAP.put("Year", "YEAR");
        FUNCTION_MAP.put("Month", "MONTH");
        FUNCTION_MAP.put("Day", "DAY");
        FUNCTION_MAP.put("Date", "DATE");
        FUNCTION_MAP.put("Today", "TODAY");
        FUNCTION_MAP.put("Now", "NOW");
        
        // Logical functions
        FUNCTION_MAP.put("If", "IF");
        FUNCTION_MAP.put("Alt", "COALESCE");
        
        // Mathematical functions
        FUNCTION_MAP.put("Round", "ROUND");
        FUNCTION_MAP.put("Floor", "FLOOR");
        FUNCTION_MAP.put("Ceil", "CEILING");
        FUNCTION_MAP.put("Sqrt", "SQRT");
        FUNCTION_MAP.put("Exp", "EXP");
        FUNCTION_MAP.put("Log", "LOG");
    }
    
    /**
     * Convert QlikSense expression to DAX
     */
    public String convertToDax(String qlikExpression, String tableName) {
        if (qlikExpression == null || qlikExpression.trim().isEmpty()) {
            return "";
        }
        
        logger.debug("Converting expression: {}", qlikExpression);
        
        String daxExpression = qlikExpression;
        
        // Step 1: Convert set analysis to CALCULATE
        daxExpression = convertSetAnalysis(daxExpression, tableName);
        
        // Step 2: Convert functions
        daxExpression = convertFunctions(daxExpression);
        
        // Step 3: Convert field references
        daxExpression = convertFieldReferences(daxExpression, tableName);
        
        // Step 4: Convert TOTAL keyword
        daxExpression = convertTotal(daxExpression, tableName);
        
        // Step 5: Convert Aggr function
        daxExpression = convertAggr(daxExpression, tableName);
        
        // Step 6: Handle special cases
        daxExpression = handleSpecialCases(daxExpression);
        
        logger.debug("Converted to DAX: {}", daxExpression);
        
        return daxExpression;
    }
    
    /**
     * Convert QlikSense set analysis to DAX CALCULATE
     * Example: Sum({<Year={2023}>} Sales) -> CALCULATE(SUM(Sales[Amount]), Year[Year] = 2023)
     */
    private String convertSetAnalysis(String expression, String tableName) {
        // Pattern to match set analysis: {<Field={Value}>}
        Pattern setPattern = Pattern.compile("(\\w+)\\s*\\(\\s*\\{<([^}]+)>\\}\\s*([^)]+)\\s*\\)");
        Matcher matcher = setPattern.matcher(expression);
        
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String function = matcher.group(1);
            String setConditions = matcher.group(2);
            String field = matcher.group(3).trim();
            
            // Convert function name
            String daxFunction = FUNCTION_MAP.getOrDefault(function, function.toUpperCase());
            
            // Parse set conditions
            String[] conditions = setConditions.split(",");
            StringBuilder filterConditions = new StringBuilder();
            
            for (String condition : conditions) {
                String[] parts = condition.split("=");
                if (parts.length == 2) {
                    String filterField = parts[0].trim();
                    String filterValue = parts[1].trim().replaceAll("[{}]", "");
                    
                    if (filterConditions.length() > 0) {
                        filterConditions.append(", ");
                    }
                    
                    // Determine table name for filter field
                    String filterTable = determineTableForField(filterField, tableName);
                    
                    filterConditions.append(filterTable)
                            .append("[").append(filterField).append("] = ")
                            .append(filterValue);
                }
            }
            
            String replacement = String.format("CALCULATE(%s(%s[%s]), %s)",
                    daxFunction, tableName, field, filterConditions.toString());
            
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        
        return result.toString();
    }
    
    /**
     * Convert QlikSense functions to DAX functions
     */
    private String convertFunctions(String expression) {
        String result = expression;
        
        for (Map.Entry<String, String> entry : FUNCTION_MAP.entrySet()) {
            String qlikFunc = entry.getKey();
            String daxFunc = entry.getValue();
            
            // Replace function names (case-insensitive)
            Pattern pattern = Pattern.compile("\\b" + qlikFunc + "\\b", Pattern.CASE_INSENSITIVE);
            result = pattern.matcher(result).replaceAll(daxFunc);
        }
        
        return result;
    }
    
    /**
     * Convert field references to table[field] format
     * Example: FieldName -> Table[FieldName]
     */
    private String convertFieldReferences(String expression, String tableName) {
        // This is a simplified implementation
        // In production, you'd need to parse the expression more carefully
        
        // Pattern to match field names (alphanumeric, underscore)
        Pattern fieldPattern = Pattern.compile("\\b([A-Za-z][A-Za-z0-9_]*)\\b");
        Matcher matcher = fieldPattern.matcher(expression);
        
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String fieldName = matcher.group(1);
            
            // Skip if it's a DAX function or keyword
            if (isDaxFunction(fieldName) || isDaxKeyword(fieldName)) {
                matcher.appendReplacement(result, fieldName);
            } else {
                // Convert to table[field] format
                String replacement = tableName + "[" + fieldName + "]";
                matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
            }
        }
        matcher.appendTail(result);
        
        return result.toString();
    }
    
    /**
     * Convert TOTAL keyword to ALL function
     * Example: Sum(Sales) / Sum(TOTAL Sales) -> SUM(Sales[Amount]) / CALCULATE(SUM(Sales[Amount]), ALL(Sales))
     */
    private String convertTotal(String expression, String tableName) {
        Pattern totalPattern = Pattern.compile("(\\w+)\\s*\\(\\s*TOTAL\\s+([^)]+)\\s*\\)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = totalPattern.matcher(expression);
        
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String function = matcher.group(1);
            String field = matcher.group(2).trim();
            
            String daxFunction = FUNCTION_MAP.getOrDefault(function, function.toUpperCase());
            String replacement = String.format("CALCULATE(%s(%s[%s]), ALL(%s))",
                    daxFunction, tableName, field, tableName);
            
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        
        return result.toString();
    }
    
    /**
     * Convert Aggr function to SUMMARIZE or ADDCOLUMNS
     * Example: Aggr(Sum(Sales), Customer) -> SUMMARIZE(Customer, Customer[Name], "Total", SUM(Sales[Amount]))
     */
    private String convertAggr(String expression, String tableName) {
        Pattern aggrPattern = Pattern.compile("Aggr\\s*\\(\\s*([^,]+)\\s*,\\s*([^)]+)\\s*\\)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = aggrPattern.matcher(expression);
        
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String aggregation = matcher.group(1).trim();
            String dimension = matcher.group(2).trim();
            
            // Convert the aggregation expression
            String daxAggregation = convertFunctions(aggregation);
            
            String replacement = String.format("SUMMARIZE(%s, %s[%s], \"Result\", %s)",
                    dimension, dimension, dimension, daxAggregation);
            
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        
        return result.toString();
    }
    
    /**
     * Handle special cases and edge scenarios
     */
    private String handleSpecialCases(String expression) {
        String result = expression;
        
        // Convert null handling
        result = result.replaceAll("null\\(\\)", "BLANK()");
        
        // Convert concatenation operator
        result = result.replaceAll("&", "&");
        
        // Handle string delimiters (QlikSense uses single quotes, DAX uses double)
        // This is simplified - need proper string parsing in production
        
        return result;
    }
    
    /**
     * Determine which table a field belongs to
     */
    private String determineTableForField(String fieldName, String defaultTable) {
        // In production, this would query the data model metadata
        // For now, return the default table
        return defaultTable;
    }
    
    /**
     * Check if a word is a DAX function
     */
    private boolean isDaxFunction(String word) {
        String[] daxFunctions = {
            "SUM", "AVERAGE", "COUNT", "MIN", "MAX", "DISTINCTCOUNT",
            "CALCULATE", "FILTER", "ALL", "ALLEXCEPT", "VALUES",
            "IF", "SWITCH", "AND", "OR", "NOT",
            "DATE", "YEAR", "MONTH", "DAY", "TODAY", "NOW",
            "UPPER", "LOWER", "LEN", "LEFT", "RIGHT", "MID", "TRIM"
        };
        
        for (String func : daxFunctions) {
            if (func.equalsIgnoreCase(word)) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Check if a word is a DAX keyword
     */
    private boolean isDaxKeyword(String word) {
        String[] daxKeywords = {
            "TRUE", "FALSE", "BLANK", "NULL", "EARLIER", "EARLIEST"
        };
        
        for (String keyword : daxKeywords) {
            if (keyword.equalsIgnoreCase(word)) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Validate DAX expression syntax
     */
    public boolean validateDax(String daxExpression) {
        // Basic validation - in production, you'd use DAX parser
        if (daxExpression == null || daxExpression.trim().isEmpty()) {
            return false;
        }
        
        // Check balanced parentheses
        int openCount = 0;
        for (char c : daxExpression.toCharArray()) {
            if (c == '(') openCount++;
            if (c == ')') openCount--;
            if (openCount < 0) return false;
        }
        
        return openCount == 0;
    }
}
