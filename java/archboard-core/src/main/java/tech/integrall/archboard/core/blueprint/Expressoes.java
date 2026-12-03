package tech.integrall.archboard.core.blueprint;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Linguagem de expressões do blueprint (ADR-008 e adendo; docs/referencia/linguagem-de-expressoes.md), no núcleo:
 * valida as expressões ao salvar o painel e roda a suíte de conformidade, que garante o mesmo comportamento do
 * interpretador TypeScript do visualizador. Interpretador próprio: lexer, parser e avaliador, sem nada que execute
 * código.
 *
 * <p>Valores: {@code null}, {@link Double}, {@link String}, {@link Boolean}, {@link List} e {@link Map} (só lido).
 */
public final class Expressoes {

    private Expressoes() {
    }

    /** Expressão já validada, pronta para avaliar. */
    public interface Expressao {
        Object avaliar(Object valor, Map<String, ?> variaveis, LimitesDeExpressao limites);
    }

    /** Valida e prepara a expressão; erro de validação sai como {@link ErroDeExpressao}. */
    public static Expressao compilar(String texto, LimitesDeExpressao limites) {
        No no = new Parser(lexer(texto)).tudo();
        if (no.profundidade() > limites.profundidade()) {
            throw validacao("profundidade", no.p);
        }
        conferir(no, Set.of(), false);
        return (valor, variaveis, lim) -> new Avaliador(normal(valor), normal(variaveis), lim).avaliar(no, Map.of());
    }

    /** Erro de validação, ou {@code null} se a expressão é válida. */
    public static ErroDeExpressao validar(String texto, LimitesDeExpressao limites) {
        try {
            compilar(texto, limites);
            return null;
        } catch (ErroDeExpressao e) {
            return e;
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Lexer

    private enum T { NUM, TXT, NOME, CHAVE, OP, FIM }

    private record Token(T t, Object v, int p) {
        String s() {
            return (String) v;
        }
    }

    private static final Set<String> PALAVRAS = Set.of("verdadeiro", "falso", "nulo", "e", "ou", "não", "nao");
    private static final List<String> OPERADORES = List.of("=>", "==", "!=", "<=", ">=", "&&", "||", "<", ">", "+", "-",
            "*", "/", "%", "!", "(", ")", "[", "]", ",", ".");

    private static ErroDeExpressao validacao(String motivo, int p) {
        return new ErroDeExpressao(ErroDeExpressao.Tipo.VALIDACAO, motivo, p);
    }

    private static ErroDeExpressao execucao(String motivo, int p) {
        return new ErroDeExpressao(ErroDeExpressao.Tipo.EXECUCAO, motivo, p);
    }

    private static boolean letra(int c) {
        return Character.isLetter(c) || c == '_';
    }

    private static boolean letraOuDigito(int c) {
        return Character.isLetterOrDigit(c) || c == '_' || Character.getType(c) == Character.LETTER_NUMBER
                || Character.getType(c) == Character.OTHER_NUMBER;
    }

    private static boolean digito(char c) {
        return c >= '0' && c <= '9';
    }

    private static List<Token> lexer(String s) {
        List<Token> out = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                i++;
                continue;
            }
            if (digito(c)) {
                int ini = i;
                while (i < s.length() && digito(s.charAt(i))) {
                    i++;
                }
                if (i + 1 < s.length() && s.charAt(i) == '.' && digito(s.charAt(i + 1))) {
                    i++;
                    while (i < s.length() && digito(s.charAt(i))) {
                        i++;
                    }
                }
                if (i < s.length() && letraOuDigito(s.codePointAt(i))) {
                    throw validacao("sintaxe", i);
                }
                out.add(new Token(T.NUM, Double.parseDouble(s.substring(ini, i)), ini));
                continue;
            }
            if (c == '"' || c == '\'') {
                int ini = i;
                StringBuilder v = new StringBuilder();
                i++;
                while (true) {
                    if (i >= s.length()) {
                        throw validacao("sintaxe", ini);
                    }
                    char d = s.charAt(i);
                    if (d == c) {
                        i++;
                        break;
                    }
                    if (d == '\\') {
                        char e = i + 1 < s.length() ? s.charAt(i + 1) : 0;
                        switch (e) {
                            case '\\' -> v.append('\\');
                            case '"' -> v.append('"');
                            case '\'' -> v.append('\'');
                            case 'n' -> v.append('\n');
                            case 't' -> v.append('\t');
                            default -> throw validacao("sintaxe", i);
                        }
                        i += 2;
                        continue;
                    }
                    v.append(d);
                    i++;
                }
                out.add(new Token(T.TXT, v.toString(), ini));
                continue;
            }
            int cp = s.codePointAt(i);
            if (letra(cp)) {
                int ini = i;
                while (i < s.length() && letraOuDigito(s.codePointAt(i))) {
                    i += Character.charCount(s.codePointAt(i));
                }
                String v = s.substring(ini, i);
                out.add(new Token(PALAVRAS.contains(v) ? T.CHAVE : T.NOME, v, ini));
                continue;
            }
            String op = null;
            for (String o : OPERADORES) {
                if (s.startsWith(o, i)) {
                    op = o;
                    break;
                }
            }
            if (op == null) {
                throw validacao("sintaxe", i);
            }
            out.add(new Token(T.OP, op, i));
            i += op.length();
        }
        out.add(new Token(T.FIM, null, s.length()));
        return out;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Árvore e parser

    private enum K { LIT, LISTA, GRUPO, NOME, CAMPO, INDICE, CHAMADA, PRED, BIN, UN }

    /** Nó da árvore. Campos usados conforme o tipo. */
    private static final class No {
        final K k;
        final int p;
        Object v;
        String nome;
        String op;
        No a;
        No b;
        List<No> filhos = List.of();

        No(K k, int p) {
            this.k = k;
            this.p = p;
        }

        int profundidade() {
            return switch (k) {
                case LIT, NOME -> 1;
                case LISTA, CHAMADA -> 1 + filhos.stream().mapToInt(No::profundidade).max().orElse(0);
                case GRUPO, UN, CAMPO, PRED -> 1 + a.profundidade();
                case INDICE, BIN -> 1 + Math.max(a.profundidade(), b.profundidade());
            };
        }
    }

    private static final Map<String, int[]> FUNCOES = Map.ofEntries(
            Map.entry("se", new int[] {3, 3}), Map.entry("maiusculas", new int[] {1, 1}),
            Map.entry("minusculas", new int[] {1, 1}), Map.entry("contem", new int[] {2, 2}),
            Map.entry("tamanho", new int[] {1, 1}), Map.entry("texto", new int[] {1, 1}),
            Map.entry("formatar", new int[] {2, 2}), Map.entry("arredondar", new int[] {1, 2}),
            Map.entry("abs", new int[] {1, 1}), Map.entry("min", new int[] {2, 2}), Map.entry("max", new int[] {2, 2}),
            Map.entry("numero", new int[] {1, 1}), Map.entry("somar", new int[] {1, 1}), Map.entry("media", new int[] {1, 1}),
            Map.entry("contar", new int[] {1, 1}), Map.entry("primeiro", new int[] {1, 1}),
            Map.entry("ultimo", new int[] {1, 1}), Map.entry("filtrar", new int[] {2, 2}),
            Map.entry("mapear", new int[] {2, 2}), Map.entry("algum", new int[] {2, 2}), Map.entry("todos", new int[] {2, 2}),
            Map.entry("hoje", new int[] {0, 0}), Map.entry("agora", new int[] {0, 0}));
    private static final Set<String> COM_PREDICADO = Set.of("filtrar", "mapear", "algum", "todos");
    private static final Set<String> RESERVADOS = Set.of("valor", "variaveis");
    private static final Set<String> COMPARADORES = Set.of("==", "!=", "<", "<=", ">", ">=");
    private static final int ANINHAMENTO_MAXIMO = 512;

    private static final class Parser {
        private final List<Token> ts;
        private int i;
        private int nivel;

        Parser(List<Token> ts) {
            this.ts = ts;
        }

        private Token atual() {
            return ts.get(i);
        }

        private boolean ehOp(String v) {
            Token t = atual();
            return t.t() == T.OP && t.s().equals(v);
        }

        private boolean ehChave(String... vs) {
            Token t = atual();
            return t.t() == T.CHAVE && List.of(vs).contains(t.s());
        }

        private void esperar(String v) {
            if (!ehOp(v)) {
                throw validacao("sintaxe", atual().p());
            }
            i++;
        }

        No tudo() {
            if (atual().t() == T.FIM) {
                throw validacao("sintaxe", 0);
            }
            No no = expr();
            if (atual().t() != T.FIM) {
                throw validacao("sintaxe", atual().p());
            }
            return no;
        }

        private No expr() {
            if (++nivel > ANINHAMENTO_MAXIMO) {
                throw validacao("profundidade", atual().p());
            }
            try {
                return ou();
            } finally {
                nivel--;
            }
        }

        private No bin(String op, No a, No b, int p) {
            No n = new No(K.BIN, p);
            n.op = op;
            n.a = a;
            n.b = b;
            return n;
        }

        private No ou() {
            No a = e();
            while (ehChave("ou") || ehOp("||")) {
                int p = atual().p();
                i++;
                a = bin("ou", a, e(), p);
            }
            return a;
        }

        private No e() {
            No a = nao();
            while (ehChave("e") || ehOp("&&")) {
                int p = atual().p();
                i++;
                a = bin("e", a, nao(), p);
            }
            return a;
        }

        private No nao() {
            if (ehChave("não", "nao") || ehOp("!")) {
                int p = atual().p();
                i++;
                if (++nivel > ANINHAMENTO_MAXIMO) {
                    throw validacao("profundidade", p);
                }
                try {
                    No n = new No(K.UN, p);
                    n.op = "não";
                    n.a = nao();
                    return n;
                } finally {
                    nivel--;
                }
            }
            return comparacao();
        }

        private No comparacao() {
            No a = soma();
            Token t = atual();
            if (t.t() == T.OP && COMPARADORES.contains(t.s())) {
                i++;
                No b = soma();
                Token u = atual();
                if (u.t() == T.OP && COMPARADORES.contains(u.s())) {
                    throw validacao("sintaxe", u.p());
                }
                return bin(t.s(), a, b, t.p());
            }
            return a;
        }

        private No soma() {
            No a = produto();
            while (ehOp("+") || ehOp("-")) {
                Token t = atual();
                i++;
                a = bin(t.s(), a, produto(), t.p());
            }
            return a;
        }

        private No produto() {
            No a = unario();
            while (ehOp("*") || ehOp("/") || ehOp("%")) {
                Token t = atual();
                i++;
                a = bin(t.s(), a, unario(), t.p());
            }
            return a;
        }

        private No unario() {
            if (ehOp("-")) {
                int p = atual().p();
                i++;
                if (++nivel > ANINHAMENTO_MAXIMO) {
                    throw validacao("profundidade", p);
                }
                try {
                    No n = new No(K.UN, p);
                    n.op = "-";
                    n.a = unario();
                    return n;
                } finally {
                    nivel--;
                }
            }
            return posfixo();
        }

        private No posfixo() {
            No a = primario();
            while (true) {
                if (ehOp(".")) {
                    int p = atual().p();
                    i++;
                    Token n = atual();
                    if (n.t() != T.NOME && n.t() != T.CHAVE) {
                        throw validacao("sintaxe", n.p());
                    }
                    i++;
                    No c = new No(K.CAMPO, p);
                    c.a = a;
                    c.nome = n.s();
                    a = c;
                } else if (ehOp("[")) {
                    int p = atual().p();
                    i++;
                    No ix = new No(K.INDICE, p);
                    ix.a = a;
                    ix.b = expr();
                    esperar("]");
                    a = ix;
                } else if (ehOp("(")) {
                    throw validacao("sintaxe", atual().p());
                } else {
                    return a;
                }
            }
        }

        private No primario() {
            Token t = atual();
            if (t.t() == T.NUM || t.t() == T.TXT) {
                i++;
                No n = new No(K.LIT, t.p());
                n.v = t.v();
                return n;
            }
            if (t.t() == T.CHAVE && Set.of("verdadeiro", "falso", "nulo").contains(t.s())) {
                i++;
                No n = new No(K.LIT, t.p());
                n.v = t.s().equals("nulo") ? null : (Object) t.s().equals("verdadeiro");
                return n;
            }
            if (ehOp("[")) {
                i++;
                List<No> itens = new ArrayList<>();
                if (!ehOp("]")) {
                    itens.add(expr());
                    while (ehOp(",")) {
                        i++;
                        itens.add(expr());
                    }
                }
                esperar("]");
                No n = new No(K.LISTA, t.p());
                n.filhos = itens;
                return n;
            }
            if (ehOp("(")) {
                i++;
                No n = new No(K.GRUPO, t.p());
                n.a = expr();
                esperar(")");
                return n;
            }
            if (t.t() == T.NOME) {
                i++;
                Token prox = atual();
                if (prox.t() == T.OP && prox.s().equals("=>")) {
                    if (RESERVADOS.contains(t.s())) {
                        throw validacao("sintaxe", t.p());
                    }
                    i++;
                    No n = new No(K.PRED, t.p());
                    n.nome = t.s();
                    n.a = expr();
                    return n;
                }
                if (prox.t() == T.OP && prox.s().equals("(")) {
                    i++;
                    List<No> args = new ArrayList<>();
                    if (!ehOp(")")) {
                        args.add(expr());
                        while (ehOp(",")) {
                            i++;
                            args.add(expr());
                        }
                    }
                    esperar(")");
                    No n = new No(K.CHAMADA, t.p());
                    n.nome = t.s();
                    n.filhos = args;
                    return n;
                }
                No n = new No(K.NOME, t.p());
                n.nome = t.s();
                return n;
            }
            throw validacao("sintaxe", t.p());
        }
    }

    private static boolean proibida(String nome) {
        return nome.equals("constructor") || nome.equals("prototype") || nome.startsWith("__");
    }

    private static void conferir(No no, Set<String> escopo, boolean predicadoPermitido) {
        switch (no.k) {
            case LIT -> {
            }
            case NOME -> {
                if (!RESERVADOS.contains(no.nome) && !escopo.contains(no.nome)) {
                    throw validacao("nome-desconhecido", no.p);
                }
            }
            case LISTA -> no.filhos.forEach(x -> conferir(x, escopo, false));
            case GRUPO, UN -> conferir(no.a, escopo, false);
            case CAMPO -> {
                conferir(no.a, escopo, false);
                if (proibida(no.nome)) {
                    throw validacao("propriedade-proibida", no.p);
                }
            }
            case INDICE -> {
                conferir(no.a, escopo, false);
                if (no.b.k == K.LIT && no.b.v instanceof String s && proibida(s)) {
                    throw validacao("propriedade-proibida", no.p);
                }
                conferir(no.b, escopo, false);
            }
            case BIN -> {
                conferir(no.a, escopo, false);
                conferir(no.b, escopo, false);
            }
            case PRED -> {
                if (!predicadoPermitido) {
                    throw validacao("predicado-fora-de-lugar", no.p);
                }
                Set<String> dentro = new HashSet<>(escopo);
                dentro.add(no.nome);
                conferir(no.a, dentro, false);
            }
            case CHAMADA -> {
                int[] aridade = FUNCOES.get(no.nome);
                if (aridade == null) {
                    throw validacao("funcao-desconhecida", no.p);
                }
                if (no.filhos.size() < aridade[0] || no.filhos.size() > aridade[1]) {
                    throw validacao("argumentos", no.p);
                }
                boolean comPredicado = COM_PREDICADO.contains(no.nome);
                for (int i = 0; i < no.filhos.size(); i++) {
                    No x = no.filhos.get(i);
                    if (comPredicado && i == 1) {
                        if (x.k != K.PRED) {
                            throw validacao("argumentos", x.p);
                        }
                        conferir(x, escopo, true);
                    } else {
                        conferir(x, escopo, false);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Avaliação

    /** Valores de fora no formato da linguagem: números como {@link Double}, listas e mapas imutáveis. */
    @SuppressWarnings("unchecked")
    static Object normal(Object v) {
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        if (v instanceof List<?> l) {
            List<Object> out = new ArrayList<>(l.size());
            l.forEach(x -> out.add(normal(x)));
            return Collections.unmodifiableList(out);
        }
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> out = new HashMap<>();
            ((Map<Object, Object>) m).forEach((k, x) -> out.put(String.valueOf(k), normal(x)));
            return Collections.unmodifiableMap(out);
        }
        return v;
    }

    private static final Pattern NUMERO = Pattern.compile("-?\\d+(\\.\\d+)?");

    /** Número em texto, sem notação exponencial e sem {@code .0} em inteiros, como o interpretador TypeScript. */
    public static String numeroEmTexto(double n) {
        if (n == Math.rint(n) && Math.abs(n) < 1e15) {
            return Long.toString((long) n);
        }
        return new BigDecimal(Double.toString(n)).stripTrailingZeros().toPlainString();
    }

    private static final class Avaliador {
        private final Object valor;
        private final Object variaveis;
        private final LimitesDeExpressao limites;
        private int ops;

        Avaliador(Object valor, Object variaveis, LimitesDeExpressao limites) {
            this.valor = valor;
            this.variaveis = variaveis == null ? Map.of() : variaveis;
            this.limites = limites;
        }

        private void passo() {
            if (++ops > limites.operacoes()) {
                throw execucao("limite-operacoes", -1);
            }
        }

        private List<?> lista(Object v, int p) {
            if (!(v instanceof List<?> l)) {
                throw execucao("tipo", p);
            }
            if (l.size() > limites.lista()) {
                throw execucao("limite-lista", p);
            }
            return l;
        }

        private double numero(Object v, int p) {
            if (!(v instanceof Double d)) {
                throw execucao("tipo", p);
            }
            return d;
        }

        private String texto(Object v, int p) {
            if (!(v instanceof String s)) {
                throw execucao("tipo", p);
            }
            return s;
        }

        private boolean booleano(Object v, int p) {
            if (!(v instanceof Boolean b)) {
                throw execucao("tipo", p);
            }
            return b;
        }

        private double finito(double n, int p) {
            if (!Double.isFinite(n)) {
                throw execucao("numero-invalido", p);
            }
            return n == 0 ? 0.0 : n;
        }

        private static Object campo(Object alvo, String nome) {
            if (!(alvo instanceof Map<?, ?> m) || proibida(nome)) {
                return null;
            }
            return m.get(nome);
        }

        Object avaliar(No no, Map<String, Object> locais) {
            passo();
            switch (no.k) {
                case LIT:
                    return no.v;
                case GRUPO:
                    return avaliar(no.a, locais);
                case NOME:
                    if (locais.containsKey(no.nome)) {
                        return locais.get(no.nome);
                    }
                    return no.nome.equals("valor") ? valor : variaveis;
                case LISTA: {
                    if (no.filhos.size() > limites.lista()) {
                        throw execucao("limite-lista", no.p);
                    }
                    List<Object> out = new ArrayList<>();
                    for (No x : no.filhos) {
                        out.add(avaliar(x, locais));
                    }
                    return Collections.unmodifiableList(out);
                }
                case CAMPO:
                    return campo(avaliar(no.a, locais), no.nome);
                case INDICE: {
                    Object alvo = avaliar(no.a, locais);
                    Object i = avaliar(no.b, locais);
                    if (alvo instanceof List<?> l && i instanceof Double d && d == Math.rint(d) && d >= 0 && d < l.size()) {
                        return l.get(d.intValue());
                    }
                    if (alvo instanceof Map<?, ?> && i instanceof String s) {
                        return campo(alvo, s);
                    }
                    return null;
                }
                case UN: {
                    Object a = avaliar(no.a, locais);
                    return no.op.equals("-") ? (Object) finito(-numero(a, no.p), no.p) : (Object) !booleano(a, no.p);
                }
                case BIN:
                    return binario(no, locais);
                case CHAMADA:
                    return chamada(no, locais);
                default:
                    throw execucao("tipo", no.p);
            }
        }

        private static boolean composto(Object v) {
            return v instanceof List<?> || v instanceof Map<?, ?>;
        }

        private Object binario(No no, Map<String, Object> locais) {
            if (no.op.equals("e") || no.op.equals("ou")) {
                boolean a = booleano(avaliar(no.a, locais), no.p);
                if (no.op.equals("e") ? !a : a) {
                    return a;
                }
                return booleano(avaliar(no.b, locais), no.p);
            }
            Object a = avaliar(no.a, locais);
            Object b = avaliar(no.b, locais);
            switch (no.op) {
                case "==", "!=": {
                    if (composto(a) || composto(b)) {
                        throw execucao("tipo", no.p);
                    }
                    boolean igual = a == null ? b == null : a.equals(b);
                    return no.op.equals("==") == igual;
                }
                case "<", "<=", ">", ">=": {
                    int cmp;
                    if (a instanceof Double x && b instanceof Double y) {
                        cmp = Double.compare(x, y) == 0 || x.doubleValue() == y.doubleValue() ? 0 : x < y ? -1 : 1;
                    } else if (a instanceof String x && b instanceof String y) {
                        cmp = x.compareTo(y);
                    } else {
                        throw execucao("tipo", no.p);
                    }
                    return switch (no.op) {
                        case "<" -> cmp < 0;
                        case "<=" -> cmp <= 0;
                        case ">" -> cmp > 0;
                        default -> cmp >= 0;
                    };
                }
                case "+":
                    if (a instanceof String x && b instanceof String y) {
                        return x + y;
                    }
                    return finito(numero(a, no.p) + numero(b, no.p), no.p);
                case "-":
                    return finito(numero(a, no.p) - numero(b, no.p), no.p);
                case "*":
                    return finito(numero(a, no.p) * numero(b, no.p), no.p);
                default: {
                    double x = numero(a, no.p);
                    double y = numero(b, no.p);
                    if (y == 0) {
                        throw execucao("divisao-por-zero", no.p);
                    }
                    return finito(no.op.equals("/") ? x / y : x % y, no.p);
                }
            }
        }

        private Object chamada(No no, Map<String, Object> locais) {
            int p = no.p;
            List<No> args = no.filhos;
            if (no.nome.equals("se")) {
                boolean c = booleano(avaliar(args.get(0), locais), p);
                return avaliar(args.get(c ? 1 : 2), locais);
            }
            if (COM_PREDICADO.contains(no.nome)) {
                List<?> l = lista(avaliar(args.get(0), locais), p);
                No pred = args.get(1);
                java.util.function.Function<Object, Object> aplicar = x -> {
                    passo();
                    Map<String, Object> dentro = new HashMap<>(locais);
                    dentro.put(pred.nome, x);
                    return avaliar(pred.a, dentro);
                };
                switch (no.nome) {
                    case "mapear": {
                        List<Object> out = new ArrayList<>();
                        for (Object x : l) {
                            out.add(aplicar.apply(x));
                        }
                        return Collections.unmodifiableList(out);
                    }
                    case "filtrar": {
                        List<Object> out = new ArrayList<>();
                        for (Object x : l) {
                            if (booleano(aplicar.apply(x), p)) {
                                out.add(x);
                            }
                        }
                        return Collections.unmodifiableList(out);
                    }
                    case "algum":
                        for (Object x : l) {
                            if (booleano(aplicar.apply(x), p)) {
                                return true;
                            }
                        }
                        return false;
                    default:
                        for (Object x : l) {
                            if (!booleano(aplicar.apply(x), p)) {
                                return false;
                            }
                        }
                        return true;
                }
            }
            List<Object> v = new ArrayList<>();
            for (No x : args) {
                v.add(avaliar(x, locais));
            }
            Object a = v.isEmpty() ? null : v.get(0);
            Object b = v.size() > 1 ? v.get(1) : null;
            switch (no.nome) {
                case "maiusculas":
                    return texto(a, p).toUpperCase(Locale.ROOT);
                case "minusculas":
                    return texto(a, p).toLowerCase(Locale.ROOT);
                case "contem":
                    return texto(a, p).contains(texto(b, p));
                case "tamanho":
                    return a instanceof String s ? (double) s.length() : (double) lista(a, p).size();
                case "texto":
                    if (a == null) {
                        return "";
                    }
                    if (a instanceof Boolean bo) {
                        return bo ? "verdadeiro" : "falso";
                    }
                    if (a instanceof String s) {
                        return s;
                    }
                    return numeroEmTexto(numero(a, p));
                case "formatar":
                    return new BigDecimal(numero(a, p)).setScale(casas(b, p), RoundingMode.HALF_UP).toPlainString();
                case "arredondar": {
                    double r = new BigDecimal(numero(a, p)).setScale(v.size() > 1 ? casas(b, p) : 0, RoundingMode.HALF_UP)
                            .doubleValue();
                    return r == 0 ? 0.0 : r;
                }
                case "abs":
                    return Math.abs(numero(a, p));
                case "min":
                    return Math.min(numero(a, p), numero(b, p));
                case "max":
                    return Math.max(numero(a, p), numero(b, p));
                case "numero": {
                    String t = texto(a, p).strip();
                    return NUMERO.matcher(t).matches() ? Double.parseDouble(t) : null;
                }
                case "somar", "media": {
                    List<?> l = lista(a, p);
                    double soma = 0;
                    for (Object x : l) {
                        passo();
                        soma += numero(x, p);
                    }
                    if (no.nome.equals("somar")) {
                        return finito(soma, p);
                    }
                    return l.isEmpty() ? null : finito(soma / l.size(), p);
                }
                case "contar":
                    return (double) lista(a, p).size();
                case "primeiro": {
                    List<?> l = lista(a, p);
                    return l.isEmpty() ? null : l.get(0);
                }
                case "ultimo": {
                    List<?> l = lista(a, p);
                    return l.isEmpty() ? null : l.get(l.size() - 1);
                }
                case "hoje":
                    return LocalDate.now().toString();
                case "agora":
                    return Instant.now().toString();
                default:
                    throw execucao("tipo", p);
            }
        }

        private int casas(Object v, int p) {
            double n = numero(v, p);
            if (n != Math.rint(n) || n < 0 || n > 10) {
                throw execucao("tipo", p);
            }
            return (int) n;
        }
    }
}
