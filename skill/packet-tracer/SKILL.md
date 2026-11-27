---
name: packet-tracer
description: Monta, configura e confere laboratórios no Cisco Packet Tracer por script, pelo ExApp PT Controle (IPC, porta 39000), e tira prints da topologia e das janelas dos dispositivos. Use quando o pedido envolver criar ou testar uma rede no Packet Tracer, ler IPs/estado de dispositivos, rodar ping ou comandos de CLI em dispositivos simulados, ou capturar telas do Packet Tracer.
---

# Packet Tracer pelo PT Controle

O PT Controle (https://github.com/helio-andrade/pt-controle) é um ExApp em Java que se conecta à IPC do Packet Tracer e executa, por reflexão, chamadas da API Java da Cisco escritas em arquivos `.ptc`.

## Antes de tudo

1. **Localize o controlador**: use a variável `PTCTL_JAR` se existir; senão, procure `ptctl.jar` em `%USERPROFILE%\Cisco Packet Tracer *\extensions\PTControle\` ou na pasta do repositório clonado. Ao lado dele precisam estar `config.properties` e `lib\`.
2. **Confira que o Packet Tracer está aberto** (`tasklist | findstr PacketTracer`) e que a IPC escuta (`netstat -ano | findstr :39000`).
3. **Teste a conexão** com `java -Dorg.apache.commons.logging.Log=org.apache.commons.logging.impl.NoOpLog -jar <ptctl.jar> -e "network().getDeviceCount()"`.
   - "sessão IPC não ficou pronta": o PT Controle não está cadastrado (Extensions > IPC > Configure Apps > Add > PTControle.pta) ou o ID/chave do `config.properties` não batem com os do `.pta`. Peça ao usuário para cadastrar; não tente contornar.
   - "does not have the necessary privilege": o `.pta` cadastrado tem poucas permissões; gere outro com as dez permissões e peça ao usuário para remover e adicionar de novo.
4. **Nunca exiba a chave** do `config.properties`.

## Rodando comandos

`java -jar ptctl.jar arquivo.ptc` ou `java -jar ptctl.jar -e "expr1" "expr2"`. Cada linha é uma cadeia de chamadas a partir do objeto raiz `ipc`:

```
$lw = appWindow().getActiveWorkspace().getLogicalWorkspace()
$n = $lw.addDevice("PC", "PC-PT", 160.0, 360.0)
network().getDevice($n).setName("PC0")
$lw.createLink("PC0", "FastEthernet0", "Switch0", "FastEthernet0/1", "ETHERNET_STRAIGHT")
network().getDevice("PC0").getPort("FastEthernet0").getIpAddress()
sleep 5000
term 9000 network().getDevice("PC0").getCommandPrompt() :: ping 192.168.1.10
@C:/caminho/topologia.png appWindow().getActiveWorkspace().getLogicalWorkspace().getWorkspaceImage("PNG")
```

- Strings viram `IPAddress` ou enums (`"PC"`, `"SERVER"`, `"SWITCH"`, `"ROUTER"`; `"ETHERNET_STRAIGHT"`, `"ETHERNET_CROSS"`, `"CONSOLE"`, `"SERIAL"`) quando o parâmetro pede; posições são `double` (use `160.0`).
- `term` funciona no prompt dos PCs (`getCommandPrompt()`) e na CLI de roteadores e switches (`getCommandLine()`).
- `@arquivo` grava bytes (a imagem da área lógica sai em PNG, só a topologia).
- Descubra métodos com `javap -cp lib\pt-cep-java-framework-9.0.0.0.jar com.cisco.pt.ipc.sim.<Classe>` (Device, HostPort, Pc, Network, DHCPServerProcess, DHCPPool, TerminalLine...) e `com.cisco.pt.ipc.ui.LogicalWorkspace`.
- Nomes de processo para `getProcess`: `DhcpServerMainProcess`, `DhcpClient`, entre outros (lista na documentação de `Device::getProcess` da ajuda do PT).

## Receitas e pegadinhas

- O Packet Tracer 9 cria sozinho um "Power Distribution Device0": ignore-o nas contagens; não apague.
- Depois de `createLink`, as portas do switch levam ~30 s para ficar `GREEN_LIGHT` (`getPort(...).getLightStatus()`).
- DHCP no servidor: `getProcess("DhcpServerMainProcess").getDhcpServerProcessByPortName("FastEthernet0")`; o pool padrão é `serverPool` (`setNetworkMask`, `setDefaultRouter`, `setDnsServerIp`, `setStartIp`, `setEndIp`, `setMaxUsers`, depois `setEnable(true)`).
- DHCP nos PCs: `setDhcpClientFlag(true)` não dispara o pedido; com os links verdes, chame `getProcess("DhcpClient").dhcpRun("FastEthernet0")` e espere ~20 s antes de conferir o IP.
- A API não salva nem abre arquivos `.pkt` (falta a permissão File Operations): peça ao usuário para salvar.
- Janelas modais abertas no PT (Configure Apps, seletores de arquivo) bloqueiam cliques na janela principal: peça ao usuário para fechá-las; não feche janelas que ele abriu sem perguntar.

## Prints das janelas

A API não abre as janelas dos dispositivos. Os scripts desta skill fazem isso sem mexer no mouse do usuário:

- `scripts/janela.ps1 -Listar` lista as janelas do Packet Tracer (título, posição, tamanho).
- `scripts/clique.ps1 -Titulo "<janela>" -X <x> -Y <y>` manda um clique por mensagem do Windows, em coordenadas relativas ao canto da janela (DPI-aware). Clicar no ícone de um dispositivo na janela "Cisco Packet Tracer" abre a janela dele.
- `scripts/janela.ps1 -Titulo "<janela>" -Saida <arquivo.png>` captura a janela com `PrintWindow`, mesmo atrás de outras.

Na janela de um PC (893x897 no PT 9.0.1): aba Desktop (190,62); IP Configuration (112,143); Command Prompt (600,143); fechar o app aberto (846,97). No servidor: Services (191,62), Desktop (263,62); em Services, DHCP (96,143). Confirme a posição capturando a janela antes de clicar.

Rode os `.ps1` com `powershell -NoProfile -ExecutionPolicy Bypass -File`. Capturas de tela inteira pegam outras janelas do usuário: só com pedido explícito. Antes de publicar prints, desfoque nomes de conta, e-mails e caminhos pessoais.
