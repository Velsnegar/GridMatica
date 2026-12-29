# GridMatica 1.5.0: relatório de QA

O pedido falava em 1.4.1, mas o código já estava na **1.5.0** (`6132ca2`), então foi ela que testei. As correções estão no branch `qa/correcoes`. A `main` não mudou, e nada foi enviado nem juntado.

Os testes no modpack usaram uma cópia da instância. Os números de linha dos defeitos são os da `main` em `6132ca2`.

## 1. Resumo

**O que é grave.** Três defeitos da 1.5.0 criam itens do nada fora do criativo (QA-01, QA-02 e QA-03). Outro perde a impressão se o servidor cair logo depois do fim (QA-04), e um arquivo `.schem` ou `.litematic` danificado pode esgotar a memória do jogo (QA-05).

**O que pode ser publicado.** O branch `qa/correcoes` corrige 9 defeitos. O build passa, e a regressão também, com uma exceção esperada, explicada na seção 5. Não encontrei nada que impeça a publicação, mas os itens "NÃO TESTADO" da seção 5 continuam sem prova.

**Desempenho.** As correções não deixaram o mod mais lento. Não fiz nenhuma otimização: o que passou das metas ou é do próprio Minecraft, ou depende de uma decisão sua (seção 6).

## 2. Achados

| ID | Severidade | Status | Onde | Impacto | Correção |
|---|---|---|---|---|---|
| QA-01 | Crítica | CONFIRMADO | `schematic/PrintRules.java:60` e `:111` | Bloco que vale vários itens custava um só: duplicava itens | `85a4e2e` |
| QA-02 | Crítica | CONFIRMADO | `station/CableNetwork.java:346` e `:366` | Dois cabos no mesmo armazenamento: material contado em dobro e bloco feito com menos itens | `d9e0344` |
| QA-03 | Crítica | CONFIRMADO | `station/StationBlockEntity.java:68` | Mover a central com `/clone … move` ou estrutura móvel duplicava combustível e melhoria | `720b85b` |
| QA-04 | Alta | CONFIRMADO | `station/StationBlockEntity.java:269`, `station/PrintJob.java:184` | Servidor cai logo após o fim: construção volta incompleta e a impressão se perde | `7f73034` |
| QA-05 | Alta | CONFIRMADO | `schematic/LitematicaFormat.java:53`, `SpongeFormat.java:28`, `LegacySchematicFormat.java:52` | Arquivo que mente o tamanho toma a memória toda | `4eefa4f` |
| QA-06 | Média | CONFIRMADO | `station/Uploads.java:28` e `:71` | Fechar o mundo durante o envio impedia imprimir no mundo seguinte | `c15221b` |
| QA-07 | Média | CONFIRMADO | `station/CableNetwork.java:366` | A central não tirava itens de armazenamentos que só entregam por um lado (caixas do Mekanism) | `7f52f27` |
| QA-08 | Média | CONFIRMADO | `client/JsonStore.java:45`, `schematic/SchematicWriter.java:40` | Durante a troca do arquivo salvo havia um instante sem arquivo nenhum | `20e5084` |
| QA-09 | Baixa | CONFIRMADO | `station/Uploads.java:86` | Disco sem gravação dizia "esquemático grande demais" | `6802b91` |
| QA-10 | Média | CONFIRMADO | `station/StationBlockEntity.java:789` (`pay`) | Sem lugar para o balde vazio, ele cai no chão; muitos baldes pesam no servidor | Decisão sua |
| QA-11 | Média | PROVÁVEL | `station/StationBlockEntity.java:376` | Qualquer erro de leitura do arquivo, mesmo passageiro, encerra a impressão | Não corrigido |
| QA-12 | Baixa | CONFIRMADO | `station/StationBlockEntity.java:578` (`tell`) | O aviso "arquivo sumiu" pode não chegar: a central carrega antes de o jogador entrar | Não corrigido |
| QA-13 | Baixa | CONFIRMADO | `station/CableNetwork.java:346` | Conector do Tom's Storage ao lado do mesmo baú: a lista mostra 6 onde há 3. Nada é duplicado | Não corrigido |
| QA-14 | Baixa | PROVÁVEL | `station/PrintJob.java` (`ENDED`, só no branch) | Queda até 5 min após o fim deixa um arquivo pequeno esquecido em `data/neomatica_prints` | Não corrigido |
| QA-15 | Baixa | CONFIRMADO | gravação de chunks do Minecraft | Depois de uma queda, a soma de baú e construção pode variar alguns itens (vi de −7 a +1 em 512) | Limite do Minecraft |
| QA-16 | — | HIPÓTESE | abertura do jogo com o Create | O Create às vezes falha ao abrir no ambiente de desenvolvimento | Ver seção 3 |

## 3. Detalhes

### QA-01: bloco que vale vários itens custava um só
- **Pré-condições:** sobrevivência; blocos de outros mods que guardam mais de um item, como a laje vertical dupla do Quark, a serragem em camadas do Immersive Engineering e a grade do Create Deco.
- **Passos:** imprimir um desses blocos e quebrar.
- **Esperado:** voltar no máximo o que foi pago.
- **Obtido:** voltava mais. Exemplo: pagar 1 laje e receber 2. Eram 4 casos errados em 8.
- **Correção:** o custo reconhece as propriedades de quantidade pelo nome e nunca é menor do que o bloco devolve ao ser quebrado (`station/Drops.java`).
- **Depois:** 8 de 8 certos. Na varredura dos 19.640 blocos do modpack, só os caules de melancia e abóbora devolvem mais do que custam, e isso é regra do Minecraft.
- **Atenção:** esses blocos agora custam mais itens. É a correção, mas os jogadores vão notar.

### QA-02: dois cabos no mesmo armazenamento
- **Passos:** encostar dois cabos da rede no mesmo armazenamento de vários blocos (cofre do Create) e imprimir com pouco material.
- **Esperado:** contar cada item uma vez e parar quando faltar.
- **Obtido:** contava em dobro e colocava bloco que custa vários itens com menos do que o preço.
- **Depois:** teste QVAULT, 7 de 7.

### QA-03: central levada por outra coisa
- **Passos:** pôr 20 carvões e 1 melhoria na central; usar `/clone … move`, ou montar uma estrutura móvel (Sable) com ela.
- **Esperado:** 20 carvões e 1 melhoria no total.
- **Obtido:** 40 carvões e 2 melhorias.
- **Correção:** a central esvazia a cópia antiga quando quem move avisa, como os baús fazem.
- **Depois:** teste QMOVE, 21 verificações certas e 0 erradas no modpack.

### QA-04: queda logo depois do fim
- **Passos:** terminar uma impressão de 400 blocos e matar o jogo antes do próximo salvamento.
- **Esperado:** ao voltar, a central retoma e termina.
- **Obtido:** o arquivo da impressão já tinha sido apagado; ficaram 87 de 400 blocos, e a impressão se perdeu.
- **Correção:** o arquivo só é apagado depois que o mundo foi salvo (6.600 ticks, cerca de 5 min) ou quando o servidor para normalmente.
- **Depois:** 400 de 400. O arquivo some sozinho após o prazo e ao parar o servidor.
- **Durante a revisão:** a primeira versão desta correção causava um erro ao parar um servidor dedicado. Foi achado no teste com dois jogadores e corrigido em `35d3edb`.

### QA-05: arquivo que mente o tamanho
- **Passos:** abrir um arquivo pequeno que declara dimensões enormes.
- **Esperado:** recusar com aviso.
- **Obtido:** o jogo reservava memória para o tamanho declarado, até faltar.
- **Depois:** `DamagedFilesTest`, 7 de 7, com arquivos cortados, com lixo e com tamanho falso.

### QA-06: fechar o mundo durante o envio
- **Passos:** mandar imprimir, sair do mundo enquanto o servidor prepara e abrir outro mundo sem fechar o jogo.
- **Esperado:** poder imprimir.
- **Obtido:** a central respondia "espere" até fechar o jogo, e o arquivo ficava esquecido.
- **Depois:** teste QSTOP, 4 de 4.

### QA-07: armazenamentos que só entregam por um lado
- **Passos:** ligar o cabo a uma caixa (bin) ou a um barril pessoal do Mekanism com material.
- **Esperado:** usar o material.
- **Obtido:** a central dizia que faltava material.
- **Depois:** de 667 blocos do modpack que guardam itens, só um resultado ruim: o aquecedor a lenha do Mekanism, que queima o item de teste, e isso é função dele.

### QA-08 e QA-09
- **QA-08:** um teste lê o arquivo sem parar enquanto ele é trocado. Antes havia instantes sem arquivo; depois, nenhum (`JsonStoreTest`).
- **QA-09:** com a pasta sem gravação, a mensagem agora diz que o servidor não conseguiu salvar (teste QDISK, 4 de 4). Criou um texto novo, em inglês e português.

### QA-10: baldes vazios no chão
- **Pré-condições:** água paga com baldes; nenhum armazenamento da rede aceita o balde de volta.
- **Obtido:** no trecho com água da Montanha, a 1000 blocos por segundo (o máximo da configuração), o servidor foi a cerca de 90 ms por tick. O JFR mostra 85% do tempo em itens no chão se empurrando e 3% na central.
- **Na velocidade padrão (64/s)** o mesmo trecho fica em 5 a 6 ms, dentro da meta.
- **Não corrigi** porque muda o comportamento: ver seção 6.

### QA-11 e QA-12 (propostas)
- **QA-11:** o caminho no código é direto: qualquer erro de `read` chama `endJob`. Proposta: tentar de novo algumas vezes e pausar, em vez de encerrar.
- **QA-12:** com dois arquivos estragados de propósito, só um aviso apareceu; em rodadas anteriores, nenhum. Proposta: guardar o aviso e mostrar quando o jogador entrar.

### QA-16: Create na abertura (HIPÓTESE)
Em 3 de 61 aberturas com a integração ligada, o Create parou com `Found unused register callbacks`. Com ela desligada foram 0 de 29, o que não prova nada: aconteceria por sorte em cerca de 23% das vezes. Esse erro só interrompe o jogo no ambiente de desenvolvimento, e não aparece nos registros guardados da instância real. A causa não foi encontrada, e **não posso garantir que o GridMatica não participa**.

### Hipótese descartada
Duas impressões criativas ao mesmo tempo: a tela já impede.

## 4. Medidas

**Aviso:** durante estas medidas havia outro Minecraft aberto no computador. A comparação entre `main` e `qa/correcoes` vale, porque a condição era a mesma, mas os valores absolutos podem estar piores do que o normal.

### Servidor (média / p95, em ms por tick)

| Cenário | `main` | `qa/correcoes` | Meta |
|---|---|---|---|
| 50 centrais a 64/s, tick inteiro | 1,91 / 2,92 | 1,90 / 3,16 | p95 ≤ 45 |
| 50 centrais a 64/s, só o mod | 0,94 / 1,41 | 0,98 / 1,54 | ≤ 10 |
| 8000 cabos e 1000 baús, tick inteiro | 2,42 / 2,81 | 2,57 / 6,99 | p95 ≤ 45 |
| 8000 cabos e 1000 baús, só o mod | 0,71 / 0,71 | 0,87 / 0,80 | ≤ 10 |
| Água com baldes, só o mod | 1,10 / 1,94 | 1,14 / 1,89 | ≤ 10 |
| Água da Montanha a 1000/s (média de cada medida) | 53, 89, 90, 94 | 92, 94, 96 | acima da meta: QA-10 |

- O 53 da `main` não se repetiu, e não sei por quê. Uma quarta medida do branch, com o JFR ligado, deu 107 ms.
- Picos isolados do mod acima de 10 ms: 11,6 ms na `main` e 14,5 ms no branch, uma vez, na rede de 8000 cabos.
- No começo de uma impressão da Montanha a 1000/s houve um tick de 411 ms (154 ms do mod), uma vez, só medido no branch.
- **Memória do servidor:** 396 MB no primeiro minuto e 390 MB no sexto, com 362 mil blocos impressos.

### Jogo (Montanha, distância 8, quadro mais longo em ms)

| Ação | `main` | `qa/correcoes` |
|---|---|---|
| Posicionar | 25 | 27 |
| Mover | 18 | 14 |
| Girar | 19 | 19 |
| Espelhar em X | 18 | 14 |
| Virar de cabeça para baixo | 29 | 28 |
| Trocar a pedra | 28 | 26 |
| Mudar camada | 13 | 10 |
| Abrir a lista de materiais | **109** | 55 |

- Uma medida de cada; as diferenças pequenas são ruído. O código do jogo que desenha não mudou.
- A lista de materiais passou de 100 ms uma vez. O relatório da 1.1.0 já registrava de 34 a 92 ms. A contagem roda em outra thread; o que sobra é a abertura da tela. Não otimizei porque o valor varia demais para provar um ganho.
- **Memória:** 10 ciclos de carregar e descarregar: 638 → 639 MB na `main`, 616 → 618 MB no branch.
- **Entrar e sair do mundo 8 vezes:** cresce cerca de 13 MB por entrada sem usar o mod e 16 MB com a Montanha. Nenhum objeto do mod aparece entre os que cresceram. O relatório da 1.1.0 achou os mesmos valores e a causa no Minecraft e na rede (Netty).

### Pendências antigas

| Pendência | Resultado |
|---|---|
| Pico no fim da impressão criativa com água | Continua: 476 ms, uma vez (antes, 574 a 701). É o Minecraft espalhando a água acumulada. Decisão sua |
| Baldes vazios no chão | Continua: QA-10. Decisão sua |
| Limite de 3 milhões de blocos ao salvar (`schematic/SchematicWriter.java:28`) | NÃO TESTADO acima do limite; não mudei |
| Modpack com 100+ mods | Testado na cópia da instância, seção 5 |
| LAN | NÃO TESTADO; servidor dedicado com dois jogadores foi testado |
| `StationBlockEntity` grande (1.215 linhas no branch) | Não recomendo dividir agora: nenhum defeito veio do tamanho dela |

## 5. O que foi testado

`./gradlew build` passa, com 82 testes: 81 certos e 1 pulado (precisa de arquivo que não está no repositório).

| Área | Resultado | Situação |
|---|---|---|
| Regressão antiga: apagar 30, NEW1 28, NEW2 43, NEW3 22, água 14, espelhar 468, engate 31 e 27 | 0 falhas | Testado |
| Regressão antiga: STATION | 57 certos, 1 errado | Esperado: o teste quer o arquivo apagado na hora, e agora ele espera (QA-04) |
| Regressão antiga: ATTACK1, trocas (1802) | — | NÃO TESTADO nesta rodada |
| Cliente malicioso: pacotes falsos, menu errado, 3000 inícios, morte e troca de dimensão no envio | 78 certos | Testado |
| Servidor dedicado com 2 jogadores | 34 certos, sem erro ao parar | Testado |
| Queda durante a impressão, arquivo apagado ou danificado | retoma; arquivo ruim encerra sem perder o que está no baú | Testado, ver QA-15 |
| Mundo da 1.4.1 aberto no branch, impressão no meio | retomou; 1728 de 1728 pedras | Testado |
| Modpack: 667 blocos que guardam itens; 403 líquidos | 1 ruim, explicado em QA-07; 0 falhas em líquidos | Testado |
| Modpack: varinha em blocos com conteúdo | 643 certos; 2 apontados são caixas criativas, infinitas por natureza | Testado |
| Varinha: regras, estados, sobrevivência, ar, telas | 0 falhas | Testado |
| Central dentro de estrutura móvel (Sable) | imprime e desenha certo | Testado |
| Shader ligado (Complementary Unbound, Sodium e Iris): central, cabos, plugues, estrutura, holograma | conferido em imagens | Testado, um shader só |
| Sem o Create | 20 certos | Testado |
| Tom's Storage | conector de inventário | Testado, ver QA-13 |
| Rede inteira do AE2 | — | NÃO TESTADO |
| WorldEdit, Construction Wands e Gravestone junto com o mod | — | NÃO TESTADO |
| Sons, ouvidos por uma pessoa | — | NÃO TESTADO |
| Queda de energia (não só do jogo) | — | NÃO TESTADO |
| Telas em janela pequena e com textos longos em todos os idiomas, nesta rodada | — | NÃO TESTADO |

### Roteiro para o que faltou
1. **LAN:** abrir um mundo para LAN, entrar com outro computador, imprimir com os dois e sair do mundo no meio. Conferir baú e blocos ao voltar.
2. **Construction Wands:** estender uma fileira de cabos com a varinha do outro mod e desfazer. Os cabos devem voltar, na mesma quantidade.
3. **Gravestone:** morrer com a varinha e melhorias no inventário e abrir o túmulo.
4. **WorldEdit:** `//copy` e `//paste` numa central com carvão. A cópia deve ter o mesmo que teria um baú copiado.
5. **AE2:** cabo encostado numa interface com itens, imprimir e comparar a quantidade antes e depois.
6. **Sons:** ouvir a central trabalhando, pausando e terminando, com várias juntas.

### Repetir os testes novos
Em jogo: `BENCH=game QA=<nome> TAG=x ./gradlew -I perf/bench/bench.init.gradle runClient`, num mundo criativo plano chamado `T`. Nomes: `QVAULT`, `QMANY`, `QMOVE`, `QSTORE`, `QSTOP`, `QDISK`, `QHACK`, `QKILL1` e `QKILL2`. Neste formato confirmei que compila; as rodadas do relatório usaram os mesmos testes a partir da minha pasta de trabalho.

## 6. Decisões suas
1. **Publicar as correções?** Falta a sua autorização para juntar `qa/correcoes` na `main` e enviar.
2. **Baldes vazios (QA-10).** Recomendo a central **pausar e avisar** quando não houver lugar para o balde. Hoje ele cai no chão e some depois de 5 minutos.
3. **Pico da água na impressão criativa.** Recomendo deixar: espalhar em vários ticks pode mudar por onde a água corre.
4. **Limite de 3 milhões de blocos ao salvar.** Recomendo manter até medir a memória com algo maior.
5. **QA-11 a QA-13.** Pequenas e sem perda de itens. Recomendo começar pela QA-11, a única que pode encerrar uma impressão boa.
