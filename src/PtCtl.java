import com.cisco.pt.IPAddress;
import com.cisco.pt.impl.IPAddressImpl;
import com.cisco.pt.impl.OptionsManager;
import com.cisco.pt.ipc.IPCFactory;
import com.cisco.pt.ipc.IPCObject;
import com.cisco.pt.ipc.ui.IPC;
import com.cisco.pt.ptmp.ConnectionNegotiationProperties;
import com.cisco.pt.ptmp.PacketTracerSession;
import com.cisco.pt.ptmp.impl.PacketTracerSessionFactoryImpl;

import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Controlador genérico do Packet Tracer pela IPC (ExApp "PT Controle").
 * Uso: java PtCtl [arquivo.ptc | -e "expr" ...]   (sem argumentos, lê comandos da entrada padrão)
 * Cada linha é uma expressão como  network().getDevice("PC0").getPort("FastEthernet0").getIpAddress()
 * ou uma atribuição  $s = network().getDevice("Server0")  ; comandos extras: sleep <ms>, echo <texto>.
 * Strings viram IPAddress ou enum quando o parâmetro pede; números inteiros viram double quando preciso.
 */
public class PtCtl {
    static final Map<String, Object> vars = new HashMap<>();
    static IPC ipc;
    static PacketTracerSession sessao;

    public static void main(String[] args) throws Exception {
        System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8"));
        Path base = Paths.get(PtCtl.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
        Properties cfg = new Properties();
        try (Reader r = Files.newBufferedReader(base.resolve("config.properties"), StandardCharsets.UTF_8)) { cfg.load(r); }

        List<String> linhas = new ArrayList<>();
        if (args.length > 0 && args[0].equals("-e")) linhas.addAll(Arrays.asList(args).subList(1, args.length));
        else if (args.length > 0) linhas.addAll(Files.readAllLines(Paths.get(args[0]), StandardCharsets.UTF_8));
        else { BufferedReader br = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)); for (String l; (l = br.readLine()) != null; ) linhas.add(l); }

        ConnectionNegotiationProperties opts = OptionsManager.getInstance().getConnectOpts();
        opts.setAuthenticationApplication(cfg.getProperty("id"));
        opts.setAuthenticationSecret(cfg.getProperty("key"));
        PacketTracerSession s = PacketTracerSessionFactoryImpl.getInstance()
                .openSession(cfg.getProperty("host", "127.0.0.1"), Integer.parseInt(cfg.getProperty("port", "39000")), opts);
        long fim = System.currentTimeMillis() + 20000;
        while (!s.isIpcReady() && System.currentTimeMillis() < fim) Thread.sleep(100);
        if (!s.isIpcReady()) { System.out.println("ERRO: sessão IPC não ficou pronta (status " + s.getSessionStatus() + ")"); System.exit(2); }
        sessao = s;
        ipc = new IPCFactory(s).getIPC();
        vars.put("ipc", ipc);

        int erros = 0;
        for (String linha : linhas) {
            String l = linha.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            try {
                if (l.startsWith("sleep ")) { Thread.sleep(Long.parseLong(l.substring(6).trim())); continue; }
                if (l.startsWith("echo ")) { System.out.println(l.substring(5)); continue; }
                if (l.startsWith("term ")) {
                    // term <ms> <expr do TerminalLine> :: <comando>   -> roda o comando e mostra a saída do terminal
                    String resto = l.substring(5).trim(); int sp = resto.indexOf(' ');
                    long ms = Long.parseLong(resto.substring(0, sp)); resto = resto.substring(sp + 1);
                    int sep = resto.indexOf("::");
                    Object tl = new Parser(resto.substring(0, sep).trim()).expr(); String cmd = resto.substring(sep + 2).trim();
                    final StringBuilder saida = new StringBuilder();
                    com.cisco.pt.ipc.events.TerminalLineEventListener lis = ev -> {
                        if (ev instanceof com.cisco.pt.ipc.events.TerminalLineEvent.OutputWritten) synchronized (saida) { saida.append(((com.cisco.pt.ipc.events.TerminalLineEvent.OutputWritten) ev).newOutput); }
                    };
                    Object reg = sessao.getEventManager().getTerminalLineEvents();
                    Method add = reg.getClass().getDeclaredMethod("addListener", com.cisco.pt.ipc.events.TerminalLineEventListener.class, com.cisco.pt.ipc.sim.TerminalLine.class);
                    add.setAccessible(true); add.invoke(reg, lis, tl);
                    ((com.cisco.pt.ipc.sim.TerminalLine) tl).enterCommand(cmd);
                    Thread.sleep(ms);
                    try { Method rm = reg.getClass().getDeclaredMethod("removeListener", com.cisco.pt.ipc.events.TerminalLineEventListener.class, com.cisco.pt.ipc.sim.TerminalLine.class); rm.setAccessible(true); rm.invoke(reg, lis, tl); } catch (Throwable ignored) { }
                    synchronized (saida) { System.out.println("> " + cmd + "\n" + saida.toString().replace("\r", "")); }
                    continue;
                }
                if (l.startsWith("@")) {
                    int sp = l.indexOf(' ');
                    String arq = l.substring(1, sp); Object v = new Parser(l.substring(sp + 1).trim()).expr();
                    List<?> lb = (List<?>) v; byte[] b = new byte[lb.size()];
                    for (int k = 0; k < b.length; k++) b[k] = ((Number) lb.get(k)).byteValue();
                    Files.write(Paths.get(arq), b);
                    System.out.println("gravado " + arq + " (" + b.length + " bytes)");
                    continue;
                }
                String alvo = null;
                if (l.startsWith("$") && l.contains("=") && l.indexOf('=') < l.indexOf('(') ) {
                    alvo = l.substring(1, l.indexOf('=')).trim(); l = l.substring(l.indexOf('=') + 1).trim();
                }
                Object v = new Parser(l).expr();
                if (alvo != null) { vars.put(alvo, v); System.out.println("$" + alvo + " = " + mostra(v)); }
                else System.out.println("> " + l + "\n  " + mostra(v));
            } catch (Throwable t) {
                erros++;
                Throwable c = t instanceof InvocationTargetException ? t.getCause() : t;
                System.out.println("> " + l + "\n  ERRO: " + c);
            }
        }
        try { s.close(); } catch (Exception ignored) { }
        System.exit(erros == 0 ? 0 : 1);
    }

    static String mostra(Object v) {
        if (v == null) return "null";
        if (v instanceof IPCObject) {
            String n = "";
            try { Method m = v.getClass().getMethod("getName"); if (m.getParameterCount() == 0) n = " \"" + m.invoke(v) + "\""; } catch (Throwable ignored) { }
            return "<" + ((IPCObject) v).getClassName() + n + ">";
        }
        if (v instanceof List) { StringBuilder b = new StringBuilder("["); for (Object o : (List<?>) v) { if (b.length() > 1) b.append(", "); b.append(mostra(o)); } return b.append("]").toString(); }
        return String.valueOf(v);
    }

    static Object chama(Object alvo, String nome, List<Object> args) throws Exception {
        if (alvo == null) {
            if (vars.get("ipc") != null) alvo = ipc; else throw new IllegalStateException("sem alvo");
        }
        List<Method> cand = new ArrayList<>();
        for (Method m : alvo.getClass().getMethods()) if (m.getName().equals(nome) && m.getParameterCount() == args.size()) cand.add(m);
        if (cand.isEmpty()) throw new NoSuchMethodException(alvo.getClass().getSimpleName() + "." + nome + "/" + args.size());
        Exception ult = null;
        for (Method m : cand) {
            Object[] conv = new Object[args.size()];
            boolean ok = true;
            Class<?>[] tp = m.getParameterTypes();
            for (int i = 0; i < tp.length && ok; i++) {
                try { conv[i] = converte(args.get(i), tp[i]); } catch (Exception e) { ok = false; ult = e; }
            }
            if (!ok) continue;
            m.setAccessible(true);
            return m.invoke(alvo, conv);
        }
        throw new IllegalArgumentException("argumentos incompatíveis para " + nome + (ult != null ? ": " + ult.getMessage() : ""));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Object converte(Object v, Class<?> t) throws Exception {
        if (v == null) { if (t.isPrimitive()) throw new IllegalArgumentException("null em primitivo"); return null; }
        if (t.isInstance(v)) return v;
        if ((t == int.class || t == Integer.class) && v instanceof Long) return ((Long) v).intValue();
        if ((t == long.class || t == Long.class) && v instanceof Long) return v;
        if ((t == short.class || t == Short.class) && v instanceof Long) return ((Long) v).shortValue();
        if ((t == byte.class || t == Byte.class) && v instanceof Long) return ((Long) v).byteValue();
        if ((t == double.class || t == Double.class) && v instanceof Number) return ((Number) v).doubleValue();
        if ((t == float.class || t == Float.class) && v instanceof Number) return ((Number) v).floatValue();
        if ((t == boolean.class || t == Boolean.class) && v instanceof Boolean) return v;
        if (t == IPAddress.class && v instanceof String) return new IPAddressImpl((String) v);
        if (t.isEnum() && v instanceof String) {
            for (Object c : t.getEnumConstants()) if (((Enum) c).name().equalsIgnoreCase((String) v)) return c;
            throw new IllegalArgumentException("valor de " + t.getSimpleName() + " desconhecido: " + v + " (opções: " + Arrays.toString(t.getEnumConstants()) + ")");
        }
        if (t == String.class) return String.valueOf(v);
        throw new IllegalArgumentException("não converte " + v.getClass().getSimpleName() + " para " + t.getSimpleName());
    }

    /** Expressão: primário ( '.' nome '(' args ')' )*  ; primário: $var | nome(args) | literal */
    static class Parser {
        final String s; int i = 0;
        Parser(String s) { this.s = s; }
        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        boolean tem(char c) { ws(); if (i < s.length() && s.charAt(i) == c) { i++; return true; } return false; }
        void exige(char c) { if (!tem(c)) throw new IllegalArgumentException("esperava '" + c + "' na posição " + i + ": " + s); }
        String nome() { ws(); int a = i; while (i < s.length() && (Character.isJavaIdentifierPart(s.charAt(i)))) i++; if (a == i) throw new IllegalArgumentException("esperava nome na posição " + i + ": " + s); return s.substring(a, i); }

        Object expr() throws Exception {
            Object v = primario();
            while (tem('.')) { String n = nome(); v = chama(v, n, args()); }
            ws(); if (i < s.length()) throw new IllegalArgumentException("sobrou texto na posição " + i + ": " + s.substring(i));
            return v;
        }
        Object exprArg() throws Exception {
            Object v = primario();
            while (tem('.')) { String n = nome(); v = chama(v, n, args()); }
            return v;
        }
        List<Object> args() throws Exception {
            exige('(');
            List<Object> a = new ArrayList<>();
            if (tem(')')) return a;
            do { a.add(exprArg()); } while (tem(','));
            exige(')');
            return a;
        }
        Object primario() throws Exception {
            ws();
            char c = s.charAt(i);
            if (c == '"') return str();
            if (c == '$') { i++; String n = nome(); if (!vars.containsKey(n)) throw new IllegalArgumentException("variável indefinida $" + n); return vars.get(n); }
            if (c == '-' || Character.isDigit(c)) return num();
            String n = nome();
            if (n.equals("true")) return true;
            if (n.equals("false")) return false;
            if (n.equals("null")) return null;
            return chama(ipc, n, args());
        }
        Object num() { int a = i; if (s.charAt(i) == '-') i++; while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++; String t = s.substring(a, i); return t.contains(".") ? (Object) Double.parseDouble(t) : (Object) Long.parseLong(t); }
        String str() {
            StringBuilder b = new StringBuilder(); i++;
            while (i < s.length() && s.charAt(i) != '"') {
                char c = s.charAt(i++);
                if (c == '\\' && i < s.length()) { char e = s.charAt(i++); b.append(e == 'n' ? '\n' : e == 't' ? '\t' : e); } else b.append(c);
            }
            exige('"'); return b.toString();
        }
    }
}
