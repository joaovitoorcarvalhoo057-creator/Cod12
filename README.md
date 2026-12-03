# COD 12 — compatibilidade Android / POCO X7

Esta revisão parte do projeto original e mantém os arquivos nativos e os recursos existentes sem reescrever a lógica nativa. As alterações concentram-se no ciclo de vida Android do serviço flutuante, permissões de sobreposição, retorno das Configurações, encerramento das threads e configuração de compilação.

## Compilação

- Gradle Wrapper 7.2 + Android Gradle Plugin 7.1.0
- Java 11
- Android SDK 30 / Build Tools 30.0.3
- NDK 23.1.7779620
- ABIs do projeto: `armeabi-v7a` e `arm64-v8a`

No GitHub Actions, execute o workflow **Build Android POCO X7** e baixe o artefato `COD12-POCO-X7-debug`.

## Instalação e primeiro uso

1. Instale o APK de depuração gerado pelo workflow.
2. Abra o aplicativo e permita **Exibir sobre outros apps** quando o Android solicitar.
3. Volte ao aplicativo; ele tenta iniciar o serviço flutuante ao retornar.
4. Se o sistema Xiaomi bloquear a inicialização em segundo plano, permita a execução automática/inicialização em segundo plano nas configurações do sistema. Os nomes dos menus variam conforme a versão do HyperOS.

## Limitações conhecidas

- Esta revisão ainda não foi compilada nem testada fisicamente no POCO X7 nesta sessão. O workflow de CI é o caminho de validação de build.
- O projeto usa `targetSdkVersion 30` para preservar a compatibilidade do código legado; isso não equivale a uma migração completa para APIs Android atuais.
- Não foram alterados os hooks, a leitura/escrita de memória, nem a lógica nativa de recursos de jogo. A revisão não certifica que essas funções operem em outro processo ou sejam compatíveis com o jogo/antitrapaça.
- Os arquivos originais com nomes enganosos foram movidos para `legacy/`; não são usados na compilação atual.

## Revisão 2 — 03/12/2026

- Os dois loops periódicos do serviço agora aguardam 250 ms após uma falha de runtime, evitando repetição acelerada e consumo desnecessário de CPU em caso de erro persistente do sistema.
- O encerramento por interrupção continua sendo respeitado.
- Nenhum código nativo de hooks, leitura/escrita de memória ou lógica de jogo foi modificado nesta revisão.

Esta revisão foi validada estruturalmente (integridade do ZIP, XML e arquivos de configuração). A compilação Android e o teste físico no POCO X7 ainda precisam ser executados pelo GitHub Actions e no aparelho.

## Reconhecimento visual de vídeo (captura autorizada)

O menu inicial agora oferece **Reconhecer vídeo na tela**. Abra primeiro um vídeo de treinamento no Media Player, volte ao Cod12 e inicie a captura. O Android exibirá a confirmação de compartilhamento/captura de tela; a análise só começa após a autorização. O serviço usa MediaProjection e ML Kit Object Detection em modo de fluxo para marcar objetos classificados como `Person`.

- A permissão de sobreposição é solicitada separadamente para desenhar as caixas.
- Para encerrar, volte ao Cod12 e use **Parar reconhecimento**.
- A detecção é genérica: não identifica facção/equipe, não garante que uma pessoa seja inimiga e pode falhar em personagens pequenos, parcialmente ocultos ou em movimento rápido.
- Conteúdos protegidos por DRM ou marcados como tela segura podem aparecer pretos e não podem ser analisados.
- O modelo do ML Kit pode precisar ser baixado pelo Google Play Services na primeira execução.
- Esta função foi pensada para análise de vídeos de treinamento autorizados. Não acessa memória, objetos internos ou dados do jogo.
