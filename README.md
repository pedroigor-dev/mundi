# Mundi

Ferramenta para buscar exercícios de forma rápida e eficiente. O professor digita a matéria e o assunto e recebe uma lista pronta para imprimir ou salvar em PDF.

Remake de um projeto de 2024, com o fluxo inspirado na ferramenta do [Clewerton Roque](https://www.linkedin.com/feed/update/urn:li:activity:6932708849091006464/).

## Rodar localmente

```sh
npm install
npm run dev
```

Use `npm run build` para validar a compilação de produção.

## Como funciona

- **Dois campos.** Matéria e assunto. A busca ignora acentos e plural (`fracao` encontra "Frações") e aceita apelidos como `mat`, `portugues` ou `hist`. Quando nada é encontrado, a tela sugere matérias ou assuntos disponíveis.
- **Cena de fundo.** Uma mão 3D real segura uma esfera de luz. A cena é renderizada com Three.js em baixa resolução e passa por um shader de dithering Bayer 8×8 de 1 bit, que gera o visual pontilhado em tinta sobre o branco.
  - A esfera é a única fonte de luz da mão (point light com sombra), então o relevo dos dedos vem da iluminação real.
  - Ao digitar, a esfera ganha energia e solta faíscas. Com um campo vazio, ela treme.
  - Ao pesquisar, ela sobe da palma com um flash e uma onda de choque, a mão abre e a câmera leva o conjunto para o canto enquanto os resultados aparecem. Na nova busca, tudo volta ao centro.
  - Com "reduzir movimento" ativo no sistema, a cena fica estática.
- **Logo.** Uma esfera em dithering com faíscas, desenhada pelo mesmo processo da cena.
- **Impressão.** A folha A4 tem estilo próprio, com nome, data e linhas de resposta.

## Créditos

- Modelo da mão: `generic-hand` do [WebXR Input Profiles](https://github.com/immersive-web/webxr-input-profiles), licença MIT (`public/models/hand-LICENSE.md`).
- Design & Dev · [@devpedro](https://www.instagram.com/devpedro.js/)
