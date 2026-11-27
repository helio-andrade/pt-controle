# PT Controle

Controlador do **Cisco Packet Tracer** pela IPC: um ExApp em Java que se conecta ao Packet Tracer pela porta 39000 e executa chamadas da API (criar dispositivos e cabos, configurar IPs e serviços, ler o estado da rede, rodar comandos no prompt dos PCs e capturar a topologia em PNG).

Testado no Packet Tracer 9.0.1 (Windows 10 e 11) com o JDK 21.

Posts no cod3x.net:

- [PT Controle: como controlar o Cisco Packet Tracer por programa, com a IPC e um ExApp em Java](https://cod3x.net/packet-tracer-ipc-pt-controle/)
- [Laboratório de DHCP no Packet Tracer montado por script](https://cod3x.net/packet-tracer-laboratorio-dhcp-por-script/)

## Conteúdo

| Arquivo | Para que serve |
|---|---|
| `src/PtCtl.java` | o controlador: lê linhas de um arquivo `.ptc` e executa cada uma por reflexão sobre a API Java da IPC |
| `compilar.cmd`, `manifest.txt` | compilam o `ptctl.jar` |
| `PTControle.xml` | modelo do arquivo de descrição do ExApp (ID, chave e permissões) |
| `gerar-pta.cmd` | criptografa o XML com o `meta.exe` do Packet Tracer e gera o `PTControle.pta` |
| `ptcontrole.cmd` | arquivo de integridade exigido pelo `.pta` (não faz nada) |
| `config.properties` | ID, chave, endereço e porta que o `ptctl.jar` usa para conectar |
| `lab-dhcp.ptc` | laboratório completo: 4 PCs, switch 2960 e servidor DHCP, com conferência e ping |
| `ferramentas/janela.ps1` | lista as janelas do Packet Tracer e captura uma delas com `PrintWindow` (funciona mesmo atrás de outras janelas) |
| `skill/packet-tracer/` | skill do Claude Code para usar o PT Controle (veja abaixo) |
| `ferramentas/clique.ps1` | manda um clique para uma janela do Packet Tracer por mensagem do Windows, sem mexer no mouse |

Os `.jar` da Cisco e da Apache não estão no repositório: veja `lib/LEIAME.txt`.

## Como usar

1. Copie as bibliotecas para `lib/` (veja `lib/LEIAME.txt`).
2. Rode `compilar.cmd` com o JDK 8 ou mais novo no `PATH`.
3. Escolha uma chave longa e aleatória e ponha a mesma em `PTControle.xml` (`<KEY>`) e em `config.properties` (`key=`). **Não publique a sua chave.**
4. Rode `gerar-pta.cmd`.
5. No Packet Tracer: **Extensions > IPC > Configure Apps > Add** e escolha o `PTControle.pta`.
6. Teste:

   ```
   java -jar ptctl.jar -e "network().getDeviceCount()"
   ```

7. Monte o lab (com a área de trabalho vazia):

   ```
   java -jar ptctl.jar lab-dhcp.ptc
   ```

## A linguagem dos arquivos .ptc

Cada linha é uma cadeia de chamadas da API Java da IPC, a partir do objeto raiz `ipc`:

```
network().getDevice("PC0").getPort("FastEthernet0").getIpAddress()
$lw = appWindow().getActiveWorkspace().getLogicalWorkspace()
$lw.addDevice("PC", "PC-PT", 160.0, 360.0)
sleep 5000
echo texto
term 9000 network().getDevice("PC0").getCommandPrompt() :: ping 192.168.1.10
@topologia.png appWindow().getActiveWorkspace().getLogicalWorkspace().getWorkspaceImage("PNG")
```

- Strings viram `IPAddress` ou valores de enum (`"PC"`, `"ETHERNET_STRAIGHT"`) quando o parâmetro pede.
- `$nome = ...` guarda o resultado; `#` começa um comentário.
- `term` digita um comando num terminal (prompt do PC ou CLI do IOS) e mostra a saída.
- `@arquivo` grava num arquivo os bytes devolvidos pela expressão.

Para descobrir os métodos disponíveis: `javap -cp lib/pt-cep-java-framework-9.0.0.0.jar com.cisco.pt.ipc.sim.Device` (troque a classe).

## Pegadinhas conhecidas

- Com poucas permissões no `.pta`, `getLogicalWorkspace` é recusado; o modelo pede as dez permissões conhecidas. A permissão "File Operations" não está incluída (o nome interno não foi descoberto).
- O Packet Tracer 9 cria sozinho um "Power Distribution Device0".
- `setDhcpClientFlag(true)` não dispara o pedido de DHCP: use `getProcess("DhcpClient").dhcpRun("FastEthernet0")` depois que as portas do switch ficarem verdes (cerca de 30 s).
- A API não abre as janelas dos dispositivos (`getDialog` devolve um objeto vazio); para prints das janelas, use as ferramentas em `ferramentas/`.

## Skill para o Claude Code

A pasta `skill/packet-tracer` é uma skill do [Claude Code](https://claude.com/claude-code) que ensina o assistente a usar o PT Controle: como rodar os comandos, as receitas do lab de DHCP, as pegadinhas e os scripts que abrem e capturam as janelas dos dispositivos.

Para instalar, copie a pasta para as skills do usuário:

```
xcopy /e /i skill\packet-tracer "%USERPROFILE%\.claude\skills\packet-tracer"
```

Se o `ptctl.jar` não estiver em `%USERPROFILE%\Cisco Packet Tracer 9.0.1\extensions\PTControle\`, defina a variável `PTCTL_JAR` com o caminho dele.

## Remover o acesso

**Extensions > IPC > Configure Apps**, selecione PT Controle e clique em **Remove**.

## Licença

MIT. O Cisco Packet Tracer, o `meta.exe` e a biblioteca `pt-cep-java-framework` são da Cisco e não fazem parte deste repositório.
