package com.luqman.inmemorydb.parser;

import com.luqman.inmemorydb.exception.DatabaseException;
import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.query.Commands;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SQLParser {

    public Commands.SqlCommand parse(String sql) {
        List<Token> tokens = tokenize(sql);
        TokenStream stream = new TokenStream(tokens);
        if (stream.peek().type == TokenType.EOF) {
            throw new DatabaseException("Empty SQL statement");
        }
        return parseStatement(stream);
    }

    private Commands.SqlCommand parseStatement(TokenStream stream) {
        String firstKeyword = stream.consumeIdentifier().upperText();
        return switch (firstKeyword) {
            case "CREATE" -> parseCreate(stream);
            case "DROP" -> parseDrop(stream);
            case "SHOW" -> parseShow(stream);
            case "DESCRIBE", "DESC" -> parseDescribe(stream);
            case "INSERT" -> parseInsert(stream);
            case "SELECT" -> parseSelect(stream);
            case "UPDATE" -> parseUpdate(stream);
            case "DELETE" -> parseDelete(stream);
            case "SAVE" -> parseSave(stream);
            case "LOAD" -> parseLoad(stream);
            default -> throw error("Unsupported statement: " + firstKeyword);
        };
    }

    private Commands.SqlCommand parseCreate(TokenStream stream) {
        String next = stream.consumeIdentifier().upperText();
        return switch (next) {
            case "TABLE" -> parseCreateTable(stream);
            case "INDEX" -> parseCreateIndex(stream);
            default -> throw error("Expected TABLE or INDEX after CREATE");
        };
    }

    private Commands.SqlCommand parseCreateTable(TokenStream stream) {
        String tableName = stream.consumeIdentifier().text();
        stream.consumeSymbol("(");
        List<Column> columns = new ArrayList<>();
        boolean expectMore = true;
        while (expectMore) {
            String columnName = stream.consumeIdentifier().text();
            DataType dataType = DataType.from(stream.consumeIdentifier().text());
            boolean primaryKey = false;
            boolean autoIncrement = false;
            while (!stream.peekSymbol(",") && !stream.peekSymbol(")")) {
                String modifier = stream.consumeIdentifier().upperText();
                if ("PRIMARY".equals(modifier)) {
                    stream.consumeIdentifier("KEY");
                    primaryKey = true;
                } else if ("AUTO_INCREMENT".equals(modifier) || "AUTOINCREMENT".equals(modifier)) {
                    autoIncrement = true;
                } else if ("AUTO".equals(modifier)) {
                    stream.consumeIdentifier("INCREMENT");
                    autoIncrement = true;
                } else if ("NOT".equals(modifier)) {
                    stream.consumeIdentifier("NULL");
                } else {
                    throw error("Unexpected column modifier: " + modifier);
                }
            }
            columns.add(new Column(columnName, dataType, primaryKey, autoIncrement));
            if (stream.peekSymbol(",")) {
                stream.consumeSymbol(",");
            } else {
                expectMore = false;
            }
        }
        stream.consumeSymbol(")");
        stream.consumeOptionalSymbol(";");
        return new Commands.CreateTable(tableName, columns);
    }

    private Commands.SqlCommand parseCreateIndex(TokenStream stream) {
        stream.consumeIdentifier("ON");
        String tableName = stream.consumeIdentifier().text();
        stream.consumeSymbol("(");
        String columnName = stream.consumeIdentifier().text();
        stream.consumeSymbol(")");
        stream.consumeOptionalSymbol(";");
        return new Commands.CreateIndex(tableName, columnName);
    }

    private Commands.SqlCommand parseDrop(TokenStream stream) {
        stream.consumeIdentifier("TABLE");
        String tableName = stream.consumeIdentifier().text();
        stream.consumeOptionalSymbol(";");
        return new Commands.DropTable(tableName);
    }

    private Commands.SqlCommand parseShow(TokenStream stream) {
        stream.consumeIdentifier("TABLES");
        stream.consumeOptionalSymbol(";");
        return new Commands.ShowTables();
    }

    private Commands.SqlCommand parseDescribe(TokenStream stream) {
        if (stream.peekIdentifier("TABLE")) {
            stream.consumeIdentifier("TABLE");
        }
        String tableName = stream.consumeIdentifier().text();
        stream.consumeOptionalSymbol(";");
        return new Commands.DescribeTable(tableName);
    }

    private Commands.SqlCommand parseInsert(TokenStream stream) {
        stream.consumeIdentifier("INTO");
        String tableName = stream.consumeIdentifier().text();
        List<String> columns = new ArrayList<>();
        if (stream.peekSymbol("(")) {
            stream.consumeSymbol("(");
            do {
                columns.add(stream.consumeIdentifier().text());
            } while (stream.consumeOptionalSymbol(","));
            stream.consumeSymbol(")");
        }
        stream.consumeIdentifier("VALUES");
        stream.consumeSymbol("(");
        List<Object> values = new ArrayList<>();
        do {
            values.add(readLiteral(stream));
        } while (stream.consumeOptionalSymbol(","));
        stream.consumeSymbol(")");
        stream.consumeOptionalSymbol(";");
        return new Commands.Insert(tableName, columns, values);
    }

    private Commands.SqlCommand parseSelect(TokenStream stream) {
        boolean distinct = stream.peekIdentifier("DISTINCT") && stream.consumeIdentifier("DISTINCT") != null;
        List<Commands.SelectItem> items = new ArrayList<>();
        do {
            items.add(parseSelectItem(stream));
        } while (stream.consumeOptionalSymbol(","));
        stream.consumeIdentifier("FROM");
        String tableName = stream.consumeIdentifier().text();
        Commands.Condition where = null;
        Commands.OrderBy orderBy = null;
        Integer limit = null;
        if (stream.peekIdentifier("WHERE")) {
            stream.consumeIdentifier("WHERE");
            where = parseCondition(stream);
        }
        if (stream.peekIdentifier("ORDER")) {
            stream.consumeIdentifier("ORDER");
            stream.consumeIdentifier("BY");
            String columnName = stream.consumeIdentifier().text();
            boolean ascending = true;
            if (stream.peekIdentifier("ASC")) {
                stream.consumeIdentifier("ASC");
            } else if (stream.peekIdentifier("DESC")) {
                stream.consumeIdentifier("DESC");
                ascending = false;
            }
            orderBy = new Commands.OrderBy(columnName, ascending);
        }
        if (stream.peekIdentifier("LIMIT")) {
            stream.consumeIdentifier("LIMIT");
            limit = Integer.parseInt(stream.consumeNumber().text());
        }
        stream.consumeOptionalSymbol(";");
        return new Commands.Select(tableName, items, where, orderBy, limit, distinct);
    }

    private Commands.SelectItem parseSelectItem(TokenStream stream) {
        if (stream.peekSymbol("*")) {
            stream.consumeSymbol("*");
            return new Commands.WildcardItem();
        }
        if (stream.peekIdentifier("COUNT") || stream.peekIdentifier("SUM") || stream.peekIdentifier("AVG") || stream.peekIdentifier("MIN") || stream.peekIdentifier("MAX")) {
            String functionName = stream.consumeIdentifier().upperText();
            stream.consumeSymbol("(");
            String columnName;
            if (stream.peekSymbol("*")) {
                stream.consumeSymbol("*");
                columnName = "*";
            } else {
                columnName = stream.consumeIdentifier().text();
            }
            stream.consumeSymbol(")");
            return new Commands.AggregateItem(Commands.AggregateFunction.valueOf(functionName), columnName);
        }
        return new Commands.ColumnItem(stream.consumeIdentifier().text());
    }

    private Commands.SqlCommand parseUpdate(TokenStream stream) {
        String tableName = stream.consumeIdentifier().text();
        stream.consumeIdentifier("SET");
        Map<String, Object> assignments = new LinkedHashMap<>();
        do {
            String columnName = stream.consumeIdentifier().text();
            stream.consumeSymbol("=");
            assignments.put(columnName, readLiteral(stream));
        } while (stream.consumeOptionalSymbol(","));
        Commands.Condition where = null;
        if (stream.peekIdentifier("WHERE")) {
            stream.consumeIdentifier("WHERE");
            where = parseCondition(stream);
        }
        stream.consumeOptionalSymbol(";");
        return new Commands.Update(tableName, assignments, where);
    }

    private Commands.SqlCommand parseDelete(TokenStream stream) {
        stream.consumeIdentifier("FROM");
        String tableName = stream.consumeIdentifier().text();
        Commands.Condition where = null;
        if (stream.peekIdentifier("WHERE")) {
            stream.consumeIdentifier("WHERE");
            where = parseCondition(stream);
        }
        stream.consumeOptionalSymbol(";");
        return new Commands.Delete(tableName, where);
    }

    private Commands.SqlCommand parseSave(TokenStream stream) {
        if (stream.peekIdentifier("DATABASE")) {
            stream.consumeIdentifier("DATABASE");
        }
        Path path = Commands.defaultSavePath();
        if (stream.peekIdentifier("TO")) {
            stream.consumeIdentifier("TO");
            path = Path.of(readPathToken(stream));
        } else if (!stream.isEnd() && !stream.peekSymbol(";")) {
            path = Path.of(readPathToken(stream));
        }
        stream.consumeOptionalSymbol(";");
        return new Commands.SaveDatabase(path);
    }

    private Commands.SqlCommand parseLoad(TokenStream stream) {
        if (stream.peekIdentifier("DATABASE")) {
            stream.consumeIdentifier("DATABASE");
        }
        Path path = Commands.defaultSavePath();
        if (stream.peekIdentifier("FROM")) {
            stream.consumeIdentifier("FROM");
            path = Path.of(readPathToken(stream));
        } else if (!stream.isEnd() && !stream.peekSymbol(";")) {
            path = Path.of(readPathToken(stream));
        }
        stream.consumeOptionalSymbol(";");
        return new Commands.LoadDatabase(path);
    }

    private Commands.Condition parseCondition(TokenStream stream) {
        Commands.Condition condition = parseAndCondition(stream);
        while (stream.peekIdentifier("OR")) {
            stream.consumeIdentifier("OR");
            condition = new Commands.LogicalCondition(condition, Commands.LogicalOperator.OR, parseAndCondition(stream));
        }
        return condition;
    }

    private Commands.Condition parseAndCondition(TokenStream stream) {
        Commands.Condition condition = parsePrimaryCondition(stream);
        while (stream.peekIdentifier("AND")) {
            stream.consumeIdentifier("AND");
            condition = new Commands.LogicalCondition(condition, Commands.LogicalOperator.AND, parsePrimaryCondition(stream));
        }
        return condition;
    }

    private Commands.Condition parsePrimaryCondition(TokenStream stream) {
        if (stream.peekSymbol("(")) {
            stream.consumeSymbol("(");
            Commands.Condition nested = parseCondition(stream);
            stream.consumeSymbol(")");
            return nested;
        }
        String columnName = stream.consumeIdentifier().text();
        Commands.ComparisonOperator operator = parseComparisonOperator(stream);
        Object value = readLiteral(stream);
        return new Commands.ComparisonCondition(columnName, operator, value);
    }

    private Commands.ComparisonOperator parseComparisonOperator(TokenStream stream) {
        Token token = stream.consume();
        return switch (token.text) {
            case "=" -> Commands.ComparisonOperator.EQ;
            case "!=" , "<>" -> Commands.ComparisonOperator.NE;
            case ">" -> Commands.ComparisonOperator.GT;
            case ">=" -> Commands.ComparisonOperator.GTE;
            case "<" -> Commands.ComparisonOperator.LT;
            case "<=" -> Commands.ComparisonOperator.LTE;
            default -> throw error("Unsupported comparison operator: " + token.text);
        };
    }

    private Object readLiteral(TokenStream stream) {
        Token token = stream.consume();
        return switch (token.type) {
            case STRING -> token.text;
            case NUMBER -> parseNumber(token.text);
            case IDENTIFIER -> switch (token.upperText()) {
                case "TRUE" -> Boolean.TRUE;
                case "FALSE" -> Boolean.FALSE;
                case "NULL" -> null;
                default -> token.text;
            };
            default -> throw error("Expected literal value but found: " + token.text);
        };
    }

    private Object parseNumber(String text) {
        if (text.contains(".")) {
            return Double.parseDouble(text);
        }
        long value = Long.parseLong(text);
        if (value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE) {
            return (int) value;
        }
        return value;
    }

    private String readPathToken(TokenStream stream) {
        Token token = stream.consume();
        if (token.type == TokenType.STRING || token.type == TokenType.IDENTIFIER) {
            return token.text;
        }
        throw error("Expected file path but found: " + token.text);
    }

    private List<Token> tokenize(String sql) {
        List<Token> tokens = new ArrayList<>();
        int index = 0;
        while (index < sql.length()) {
            char character = sql.charAt(index);
            if (Character.isWhitespace(character)) {
                index++;
                continue;
            }
            if (character == '(' || character == ')' || character == ',' || character == '*' || character == ';') {
                tokens.add(new Token(TokenType.SYMBOL, String.valueOf(character)));
                index++;
                continue;
            }
            if (character == '=' ) {
                tokens.add(new Token(TokenType.SYMBOL, "="));
                index++;
                continue;
            }
            if (character == '!' || character == '<' || character == '>') {
                String operator = String.valueOf(character);
                if (index + 1 < sql.length()) {
                    char next = sql.charAt(index + 1);
                    if (next == '=' || (character == '<' && next == '>')) {
                        operator += next;
                        index++;
                    }
                }
                tokens.add(new Token(TokenType.SYMBOL, operator));
                index++;
                continue;
            }
            if (character == '\'') {
                StringBuilder builder = new StringBuilder();
                index++;
                while (index < sql.length()) {
                    char current = sql.charAt(index);
                    if (current == '\'') {
                        if (index + 1 < sql.length() && sql.charAt(index + 1) == '\'') {
                            builder.append('\'');
                            index += 2;
                            continue;
                        }
                        break;
                    }
                    builder.append(current);
                    index++;
                }
                if (index >= sql.length() || sql.charAt(index) != '\'') {
                    throw error("Unterminated string literal");
                }
                tokens.add(new Token(TokenType.STRING, builder.toString()));
                index++;
                continue;
            }
            if (Character.isDigit(character)) {
                int start = index;
                while (index < sql.length() && (Character.isDigit(sql.charAt(index)) || sql.charAt(index) == '.')) {
                    index++;
                }
                tokens.add(new Token(TokenType.NUMBER, sql.substring(start, index)));
                continue;
            }
            if (Character.isLetter(character) || character == '_') {
                int start = index;
                while (index < sql.length() && (Character.isLetterOrDigit(sql.charAt(index)) || sql.charAt(index) == '_' )) {
                    index++;
                }
                tokens.add(new Token(TokenType.IDENTIFIER, sql.substring(start, index)));
                continue;
            }
            throw error("Unexpected character: " + character);
        }
        tokens.add(new Token(TokenType.EOF, "<EOF>"));
        return tokens;
    }

    private DatabaseException error(String message) {
        return new DatabaseException(message);
    }

    private enum TokenType {
        IDENTIFIER,
        NUMBER,
        STRING,
        SYMBOL,
        EOF
    }

    private record Token(TokenType type, String text) {
        String upperText() {
            return text.toUpperCase(Locale.ROOT);
        }
    }

    private final class TokenStream {
        private final List<Token> tokens;
        private int position;

        private TokenStream(List<Token> tokens) {
            this.tokens = tokens;
        }

        private Token peek() {
            return tokens.get(position);
        }

        private boolean isEnd() {
            return peek().type == TokenType.EOF;
        }

        private Token consume() {
            return tokens.get(position++);
        }

        private Token consumeIdentifier() {
            Token token = consume();
            if (token.type != TokenType.IDENTIFIER) {
                throw error("Expected identifier but found: " + token.text);
            }
            return token;
        }

        private Token consumeIdentifier(String expected) {
            Token token = consumeIdentifier();
            if (!token.upperText().equals(expected.toUpperCase(Locale.ROOT))) {
                throw error("Expected " + expected + " but found: " + token.text);
            }
            return token;
        }

        private Token consumeNumber() {
            Token token = consume();
            if (token.type != TokenType.NUMBER) {
                throw error("Expected number but found: " + token.text);
            }
            return token;
        }

        private void consumeSymbol(String symbol) {
            Token token = consume();
            if (token.type != TokenType.SYMBOL || !token.text.equals(symbol)) {
                throw error("Expected '" + symbol + "' but found: " + token.text);
            }
        }

        private boolean consumeOptionalSymbol(String symbol) {
            if (peekSymbol(symbol)) {
                position++;
                return true;
            }
            return false;
        }

        private boolean peekSymbol(String symbol) {
            Token token = peek();
            return token.type == TokenType.SYMBOL && token.text.equals(symbol);
        }

        private boolean peekIdentifier(String expected) {
            Token token = peek();
            return token.type == TokenType.IDENTIFIER && token.upperText().equals(expected.toUpperCase(Locale.ROOT));
        }
    }
}
