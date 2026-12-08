# Como adicionar ou ajustar uma fonte

Edite `backend/src/main/resources/sources.json` e reinicie o backend. Para manter configurações fora do repositório, use `MUNDI_SOURCES=file:C:/caminho/sources.json` (no Linux, `file:/caminho/sources.json`).

| Campo | Finalidade |
| --- | --- |
| `name` | Nome público mostrado junto à questão |
| `host` | Host exato permitido, sem protocolo |
| `indexUrl` | Índice HTTPS que lista links para exercícios |
| `subject` | Matéria apresentada na interface |
| `contentSelector` | Contêiner principal do conteúdo |
| `headingSelector` | Títulos `Questão N` ou `Exercício N` |
| `removeSelector` | Respostas, anúncios e controles a remover |
| `stopBeforeSelector` | Interrompe a questão antes de um bloco, por exemplo o contêiner do gabarito |
| `stopAfterSelector` | Encerra a questão após um bloco que contém todo o enunciado e alternativas |
| `version` | Versão das regras, devolvida com os resultados |

1. Confira os termos e o robots.txt da fonte. Não configure sites que exigem autenticação ou contorno de bloqueios.
2. Identifique um índice com links visíveis no HTML; o crawler não executa JavaScript.
3. Inspecione uma página simples, uma questão com imagem e uma com gabarito dentro de um componente interativo.
4. Configure os seletores e crie uma fixture com texto próprio que reproduza o HTML. Cubra no teste a exclusão do gabarito e de anúncios.
5. Aumente `version`, execute `mvnw test` e faça uma busca real pontual.
6. Confira origem, enunciados incompletos, fórmulas e avisos. Publique um commit que explique a mudança observada no site.

O parser inicial exige títulos de questão numerados. Sites com outra organização precisam de um novo adaptador de extração. PDFs, páginas com renderização obrigatória por JavaScript e coleta automática de imagens não são suportados nesta etapa.
