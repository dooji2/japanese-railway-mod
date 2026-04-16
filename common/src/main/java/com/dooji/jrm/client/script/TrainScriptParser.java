package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;

import java.util.ArrayList;
import java.util.List;

public class TrainScriptParser {
    public static TrainScript parse(String scriptId, String source) {
        List<ScriptStatement> statements = new ArrayList<>();
        String[] lines = source.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String raw = stripInlineComments(lines[i]).trim();
            if (raw.isEmpty() || raw.startsWith("#") || raw.startsWith("//")) {
                continue;
            }

            try {
                statements.add(parseLine(raw));
            } catch (RuntimeException exception) {
                Constants.LOGGER.warn("Script {} line {}: {}", scriptId, i + 1, exception.getMessage());
            }
        }

        return new TrainScript(scriptId, List.copyOf(statements));
    }

    private static String stripInlineComments(String line) {
        boolean inString = false;
        char stringChar = 0;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inString) {
                if (ch == '\\') {
                    i++;
                    continue;
                }

                if (ch == stringChar) {
                    inString = false;
                }

                continue;
            }

            if (ch == '"' || ch == '\'') {
                inString = true;
                stringChar = ch;
                continue;
            }

            if (ch == '#') {
                return line.substring(0, i);
            }

            if (ch == '/' && i + 1 < line.length() && line.charAt(i + 1) == '/') {
                return line.substring(0, i);
            }
        }

        return line;
    }

    private static ScriptStatement parseLine(String line) {
        if (matchesFunctionCall(line, "rotate")) {
            Parser parser = new Parser(line);
            parser.expect(TokenType.IDENT);
            parser.expect(TokenType.LPAREN);
            return parseRotate(parser);
        }

        if (matchesFunctionCall(line, "offset")) {
            Parser parser = new Parser(line);
            parser.expect(TokenType.IDENT);
            parser.expect(TokenType.LPAREN);
            return parseOffset(parser);
        }

        if (matchesFunctionCall(line, "emissive")) {
            Parser parser = new Parser(line);
            parser.expect(TokenType.IDENT);
            parser.expect(TokenType.LPAREN);
            return parseEmissive(parser);
        }

        if (matchesFunctionCall(line, "log") || matchesFunctionCall(line, "debug")) {
            Parser parser = new Parser(line);
            parser.expect(TokenType.IDENT);
            parser.expect(TokenType.LPAREN);
            return parseLog(parser);
        }

        Parser parser = new Parser(line);
        if (parser.check(TokenType.IDENT) && "part".equals(parser.currentToken().text()) && parser.peek(TokenType.LBRACKET)) {
            parser.expect(TokenType.IDENT);
            return parsePartPropertyAssignment(parser);
        }

        ScriptExpression expression = parser.parseExpression();
        if (parser.match(TokenType.EQ)) {
            if (!(expression instanceof VariableExpr variableExpr)) {
                throw new IllegalArgumentException("Expected variable assignment target");
            }

            ScriptExpression value = parser.parseExpression();
            parser.expect(TokenType.EOF);
            return new AssignmentStatement(variableExpr.name, value);
        }

        parser.expect(TokenType.EOF);
        return new ExpressionStatement(expression);
    }

    private static boolean matchesFunctionCall(String line, String name) {
        if (!line.startsWith(name)) {
            return false;
        }

        int index = name.length();
        while (index < line.length() && Character.isWhitespace(line.charAt(index))) {
            index++;
        }

        return index < line.length() && line.charAt(index) == '(';
    }

    private static ScriptStatement parsePartPropertyAssignment(Parser parser) {
        parser.expect(TokenType.LBRACKET);
        String partName = parser.expect(TokenType.STRING).text();
        parser.expect(TokenType.RBRACKET);
        parser.expect(TokenType.DOT);
        String propertyName = parser.expect(TokenType.IDENT).text();
        parser.expect(TokenType.EQ);
        ScriptExpression value = parser.parseExpression();
        parser.expect(TokenType.EOF);
        return new PartPropertyStatement(partName, propertyName, value);
    }

    private static ScriptStatement parseRotate(Parser parser) {
        String pattern = parser.expect(TokenType.STRING).text();
        parser.expect(TokenType.COMMA);
        String axisRaw = parser.expect(TokenType.STRING).text();
        parser.expect(TokenType.COMMA);
        ScriptExpression degrees = parser.parseExpression();
        parser.expect(TokenType.RPAREN);
        parser.expect(TokenType.EOF);
        ScriptAxis axis = ScriptAxis.fromString(axisRaw);
        return new RotateStatement(pattern, axis, degrees);
    }

    private static ScriptStatement parseOffset(Parser parser) {
        String pattern = parser.expect(TokenType.STRING).text();
        parser.expect(TokenType.COMMA);
        ScriptExpression offsetX = parser.parseExpression();
        parser.expect(TokenType.COMMA);
        ScriptExpression offsetY = parser.parseExpression();
        parser.expect(TokenType.COMMA);
        ScriptExpression offsetZ = parser.parseExpression();
        parser.expect(TokenType.RPAREN);
        parser.expect(TokenType.EOF);
        return new OffsetStatement(pattern, offsetX, offsetY, offsetZ);
    }

    private static ScriptStatement parseEmissive(Parser parser) {
        String pattern = parser.expect(TokenType.STRING).text();
        parser.expect(TokenType.COMMA);
        ScriptExpression value = parser.parseExpression();
        Integer color = null;
        if (parser.match(TokenType.COMMA)) {
            if (parser.check(TokenType.STRING)) {
                color = parseHexColor(parser.expect(TokenType.STRING).text());
            } else if (parser.check(TokenType.NUMBER)) {
                color = ((int) parser.expect(TokenType.NUMBER).number()) & 0xFFFFFF;
            } else {
                throw new IllegalArgumentException("Expected color literal for emissive tint");
            }
        }

        parser.expect(TokenType.RPAREN);
        parser.expect(TokenType.EOF);
        return new EmissiveStatement(pattern, value, color);
    }

    private static int parseHexColor(String raw) {
        String value = raw.trim();
        if (value.startsWith("#")) {
            value = value.substring(1);
        } else if (value.startsWith("0x") || value.startsWith("0X")) {
            value = value.substring(2);
        }

        if (value.length() != 6) {
            throw new IllegalArgumentException("Color must be 6 hex digits: " + raw);
        }

        try {
            return Integer.parseInt(value, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid hex color: " + raw);
        }
    }

    private static ScriptStatement parseLog(Parser parser) {
        if (parser.check(TokenType.STRING)) {
            String message = parser.expect(TokenType.STRING).text();
            if (parser.match(TokenType.COMMA)) {
                ScriptExpression value = parser.parseExpression();
                parser.expect(TokenType.RPAREN);
                parser.expect(TokenType.EOF);
                return new LogStatement(message, value);
            }

            parser.expect(TokenType.RPAREN);
            parser.expect(TokenType.EOF);
            return new LogStatement(message, null);
        }

        ScriptExpression value = parser.parseExpression();
        parser.expect(TokenType.RPAREN);
        parser.expect(TokenType.EOF);
        return new LogStatement(null, value);
    }

    enum TokenType {
        IDENT,
        NUMBER,
        STRING,
        PLUS,
        MINUS,
        STAR,
        SLASH,
        PERCENT,
        LPAREN,
        RPAREN,
        LBRACKET,
        RBRACKET,
        COMMA,
        DOT,
        EQ,
        EOF
    }

    private static class Tokenizer {
        private final String input;
        private int index;

        private Tokenizer(String input) {
            this.input = input;
        }

        Token next() {
            skipWhitespace();
            if (index >= input.length()) {
                return new Token(TokenType.EOF, "", 0.0);
            }

            char ch = input.charAt(index);
            if (isIdentifierStart(ch)) {
                int start = index++;
                while (index < input.length() && isIdentifierPart(input.charAt(index))) {
                    index++;
                }

                String text = input.substring(start, index);
                return new Token(TokenType.IDENT, text, 0.0);
            }

            if (ch == '"' || ch == '\'') {
                return readString(ch);
            }

            if (isNumberStart(ch)) {
                return readNumber();
            }

            index++;
            return switch (ch) {
                case '+' -> new Token(TokenType.PLUS, "+", 0.0);
                case '-' -> new Token(TokenType.MINUS, "-", 0.0);
                case '*' -> new Token(TokenType.STAR, "*", 0.0);
                case '/' -> new Token(TokenType.SLASH, "/", 0.0);
                case '%' -> new Token(TokenType.PERCENT, "%", 0.0);
                case '(' -> new Token(TokenType.LPAREN, "(", 0.0);
                case ')' -> new Token(TokenType.RPAREN, ")", 0.0);
                case '[' -> new Token(TokenType.LBRACKET, "[", 0.0);
                case ']' -> new Token(TokenType.RBRACKET, "]", 0.0);
                case ',' -> new Token(TokenType.COMMA, ",", 0.0);
                case '.' -> new Token(TokenType.DOT, ".", 0.0);
                case '=' -> new Token(TokenType.EQ, "=", 0.0);
                default -> throw new IllegalArgumentException("Unexpected char: " + ch);
            };
        }

        private void skipWhitespace() {
            while (index < input.length()) {
                char ch = input.charAt(index);
                if (ch == ' ' || ch == '\t') {
                    index++;
                } else {
                    break;
                }
            }
        }

        private Token readString(char quote) {
            index++;
            StringBuilder sb = new StringBuilder();
            while (index < input.length()) {
                char ch = input.charAt(index++);
                if (ch == quote) {
                    return new Token(TokenType.STRING, sb.toString(), 0.0);
                }

                if (ch == '\\' && index < input.length()) {
                    char next = input.charAt(index++);
                    sb.append(switch (next) {
                        case 'n' -> '\n';
                        case 't' -> '\t';
                        case '\\' -> '\\';
                        case '\'' -> '\'';
                        case '"' -> '"';
                        default -> next;
                    });
                } else {
                    sb.append(ch);
                }
            }

            throw new IllegalArgumentException("Unterminated string");
        }

        private Token readNumber() {
            int start = index;
            if (input.charAt(index) == '.') {
                index++;
            }
            while (index < input.length()) {
                char ch = input.charAt(index);
                if (Character.isDigit(ch) || ch == '.') {
                    index++;
                } else {
                    break;
                }
            }

            String text = input.substring(start, index);
            try {
                return new Token(TokenType.NUMBER, text, Double.parseDouble(text));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid number: " + text);
            }
        }

        private static boolean isIdentifierStart(char ch) {
            return Character.isLetter(ch) || ch == '_';
        }

        private static boolean isIdentifierPart(char ch) {
            return Character.isLetterOrDigit(ch) || ch == '_';
        }

        private boolean isNumberStart(char ch) {
            if (Character.isDigit(ch)) {
                return true;
            }

            return ch == '.' && index + 1 < input.length() && Character.isDigit(input.charAt(index + 1));
        }
    }

    private static class Parser {
        private final Tokenizer tokenizer;
        private Token current;
        private Token previous;

        private Parser(String line) {
            this.tokenizer = new Tokenizer(line);
            this.current = tokenizer.next();
        }

        ScriptExpression parseExpression() {
            return parseAdditive();
        }

        private ScriptExpression parseAdditive() {
            ScriptExpression expression = parseMultiplicative();
            while (match(TokenType.PLUS) || match(TokenType.MINUS)) {
                Token operatorToken = previous();
                ScriptExpression right = parseMultiplicative();
                expression = new BinaryExpr(operatorToken.type(), expression, right);
            }

            return expression;
        }

        private ScriptExpression parseMultiplicative() {
            ScriptExpression expression = parseUnary();
            while (match(TokenType.STAR) || match(TokenType.SLASH) || match(TokenType.PERCENT)) {
                Token operatorToken = previous();
                ScriptExpression right = parseUnary();
                expression = new BinaryExpr(operatorToken.type(), expression, right);
            }

            return expression;
        }

        private ScriptExpression parseUnary() {
            if (match(TokenType.MINUS) || match(TokenType.PLUS)) {
                Token operatorToken = previous();
                ScriptExpression right = parseUnary();
                return new UnaryExpr(operatorToken.type(), right);
            }

            return parsePostfix();
        }

        private ScriptExpression parsePostfix() {
            ScriptExpression expression = parsePrimary();
            while (true) {
                if (match(TokenType.DOT)) {
                    expression = new MemberExpr(expression, expect(TokenType.IDENT).text());
                    continue;
                }

                if (match(TokenType.LPAREN)) {
                    List<ScriptExpression> args = new ArrayList<>();
                    if (!check(TokenType.RPAREN)) {
                        do {
                            args.add(parseExpression());
                        } while (match(TokenType.COMMA));
                    }

                    expect(TokenType.RPAREN);
                    expression = new CallExpr(expression, args);
                    continue;
                }

                break;
            }

            return expression;
        }

        private ScriptExpression parsePrimary() {
            if (match(TokenType.NUMBER)) {
                return new LiteralExpr(ScriptValue.number(previous().number()));
            }

            if (match(TokenType.STRING)) {
                return new LiteralExpr(ScriptValue.text(previous().text()));
            }

            if (match(TokenType.IDENT)) {
                return new VariableExpr(previous().text());
            }

            if (match(TokenType.LPAREN)) {
                ScriptExpression groupExpression = parseExpression();
                expect(TokenType.RPAREN);
                return groupExpression;
            }

            throw new IllegalArgumentException("Unexpected token: " + current.text());
        }

        Token currentToken() {
            return current;
        }

        boolean peek(TokenType type) {
            int index = tokenizer.index;
            Token token = tokenizer.next();
            tokenizer.index = index;
            return token.type() == type;
        }

        Token expect(TokenType type) {
            if (current.type() == type) {
                Token token = current;
                previous = current;
                current = tokenizer.next();
                return token;
            }

            throw new IllegalArgumentException("Expected " + type + " but found " + current.type());
        }

        boolean match(TokenType type) {
            if (current.type() == type) {
                previous = current;
                current = tokenizer.next();
                return true;
            }

            return false;
        }

        boolean check(TokenType type) {
            return current.type() == type;
        }

        Token previous() {
            return previous;
        }
    }

    private static class LiteralExpr implements ScriptExpression {
        private final ScriptValue value;

        private LiteralExpr(ScriptValue value) {
            this.value = value;
        }

        @Override
        public ScriptValue evaluate(ScriptExecution exec) {
            return value;
        }
    }

    private static class VariableExpr implements ScriptExpression {
        private final String name;

        private VariableExpr(String name) {
            this.name = name;
        }

        @Override
        public ScriptValue evaluate(ScriptExecution exec) {
            return exec.getValue(name);
        }
    }

    private static class MemberExpr implements ScriptExpression {
        private final ScriptExpression target;
        private final String name;

        private MemberExpr(ScriptExpression target, String name) {
            this.target = target;
            this.name = name;
        }

        @Override
        public ScriptValue evaluate(ScriptExecution exec) {
            return exec.getMemberValue(target.evaluate(exec), name);
        }
    }

    private static class UnaryExpr implements ScriptExpression {
        private final TokenType operatorType;
        private final ScriptExpression right;

        private UnaryExpr(TokenType operatorType, ScriptExpression right) {
            this.operatorType = operatorType;
            this.right = right;
        }

        @Override
        public ScriptValue evaluate(ScriptExecution exec) {
            double value = right.evaluate(exec).asNumber();
            if (operatorType == TokenType.MINUS) {
                return ScriptValue.number(-value);
            }

            return ScriptValue.number(value);
        }
    }

    private static class BinaryExpr implements ScriptExpression {
        private final TokenType operatorType;
        private final ScriptExpression left;
        private final ScriptExpression right;

        private BinaryExpr(TokenType operatorType, ScriptExpression left, ScriptExpression right) {
            this.operatorType = operatorType;
            this.left = left;
            this.right = right;
        }

        @Override
        public ScriptValue evaluate(ScriptExecution exec) {
            ScriptValue leftValue = left.evaluate(exec);
            ScriptValue rightValue = right.evaluate(exec);
            if (operatorType == TokenType.PLUS && (leftValue.text() != null || rightValue.text() != null)) {
                return ScriptValue.text(leftValue.asText() + rightValue.asText());
            }

            double leftNumber = leftValue.asNumber();
            double rightNumber = rightValue.asNumber();
            return switch (operatorType) {
                case PLUS -> ScriptValue.number(leftNumber + rightNumber);
                case MINUS -> ScriptValue.number(leftNumber - rightNumber);
                case STAR -> ScriptValue.number(leftNumber * rightNumber);
                case SLASH -> ScriptValue.number(rightNumber == 0.0 ? 0.0 : leftNumber / rightNumber);
                case PERCENT -> ScriptValue.number(rightNumber == 0.0 ? 0.0 : leftNumber % rightNumber);
                default -> ScriptValue.zero();
            };
        }
    }

    private static class CallExpr implements ScriptExpression {
        private final ScriptExpression target;
        private final List<ScriptExpression> arguments;

        private CallExpr(ScriptExpression target, List<ScriptExpression> arguments) {
            this.target = target;
            this.arguments = arguments;
        }

        @Override
        public ScriptValue evaluate(ScriptExecution exec) {
            ScriptValue resolvedTarget = target.evaluate(exec);
            List<ScriptValue> resolved = new ArrayList<>();
            for (ScriptExpression argument : arguments) {
                resolved.add(argument.evaluate(exec));
            }

            return exec.callValue(resolvedTarget, resolved);
        }
    }

    private record Token(TokenType type, String text, double number) {}
}
