O iPhone não instala este arquivo sozinho. A Apple pede que ele seja assinado com um ID Apple. Dá para fazer isso no próprio iPhone, com o iOS 27, ou num computador.

Os dois jeitos pedem a senha do ID Apple, então crie um só para isso. O grátis serve.

## Sem computador

Precisa de iPhone 11 ou mais novo, com iOS 27 e Wi-Fi.

1. No iPhone, instale dois apps grátis da App Store: [a-Shell mini](https://apps.apple.com/app/id1543537943) e [Clash Mi](https://apps.apple.com/app/id6744321968).
2. Copie o link abaixo, cole na barra do Safari e toque em Ir. No Clash Mi, toque em **Add**, escolha **BariStore** e ligue a chave do topo.

   ```
   clashmi://install-config?url=https%3A%2F%2Fbarismd.github.io%2FBariStore%2Floopback.yaml&name=BariStore
   ```

3. Faça o mesmo com este link. O a-Shell mini baixa o [BariStore](https://github.com/barismd/BariStore), uma loja grátis e aberta. Se pedir a rede local, toque em **Permitir**. Quando a loja abrir, toque em **Iniciar pareamento**.

   ```
   ashellmini://cd%20~/Documents%0Acurl%20-fsSL%20https%3A%2F%2Fbarismd.github.io%2FBariStore%2Finstall.sh%20%7C%20sh%0Abaristore%20open%20sourceapp%20https%3A%2F%2Fgithub.com%2FLzdeveloperbr%2FMetrolist%2Freleases%2Fdownload%2Fiphone%2Flanfy-altstore.json%20com.lzdeveloper.lanfy
   ```

4. Abra **Ajustes > Privacidade e Segurança > Modo de Desenvolvedor**, ligue a chave e reinicie o iPhone. Se já estava ligado, vá para o passo 6.
5. O reinício desliga a conexão. Ligue de novo a chave do Clash Mi, abra este link e toque em **Iniciar pareamento** outra vez.

   ```
   ashellmini://baristore%20open%20sourceapp%20https%3A%2F%2Fgithub.com%2FLzdeveloperbr%2FMetrolist%2Freleases%2Fdownload%2Fiphone%2Flanfy-altstore.json%20com.lzdeveloper.lanfy
   ```

6. Volte à página do Modo de Desenvolvedor. No fim dela, toque na opção de parear com o BariStore. Digite a senha do iPhone e o código de 6 números que aparece na janelinha.
7. No a-Shell mini, entre com o ID Apple. Depois toque em **Abrir a loja**, em **Adicionar** e em **Instalar**.
8. Abra **Ajustes > Geral > Gerenciamento de Dispositivo e VPN**, toque no ID Apple e em **Confiar**. Abra o Lanfy.

Para renovar a cada 7 dias, ligue o Clash Mi, digite `baristore` no a-Shell mini e toque em **Meus Apps > Renovar todos**.

Se um passo estiver diferente, confira o [site do BariStore](https://barismd.github.io/BariStore/), que também está em português.

## Com computador

- iPhone ou iPad com iOS 15 ou mais novo, e o cabo dele.
- Um computador com Windows ou Mac.

1. No computador, baixe o [Lanfy.ipa](https://github.com/Lzdeveloperbr/Metrolist/releases/download/iphone/Lanfy.ipa).
2. Instale o [Sideloadly](https://sideloadly.io). No Windows, instale também o iTunes e o iCloud pelo site da Apple. As versões da Microsoft Store não servem.
3. Ligue o iPhone no computador com o cabo e toque em **Confiar** no iPhone.
4. Abra o Sideloadly, arraste o Lanfy.ipa para dentro dele, escreva o ID Apple e clique em **Start**.
5. No iPhone, abra **Ajustes > Geral > Gerenciamento de Dispositivo e VPN**, toque no ID Apple e depois em **Confiar**.
6. No iOS 16 ou mais novo, ligue **Ajustes > Privacidade e Segurança > Modo de Desenvolvedor**. O iPhone reinicia.
7. Abra o Lanfy.

## Renovar a cada 7 dias

Com um ID Apple grátis, a Apple faz o app parar de abrir depois de 7 dias. As músicas e playlists continuam guardadas. No computador, repita o passo 4 com o mesmo ID Apple. O Sideloadly também renova sozinho quando o computador está ligado e encontra o iPhone no Wi-Fi ou no cabo.

Não apague o Lanfy para renovar, porque isso apaga as músicas baixadas.

## SideStore

O [SideStore](https://docs.sidestore.io/docs/installation/prerequisites) precisa do computador só na primeira vez e também funciona com Linux. Depois de instalar, adicione esta fonte nele e instale o Lanfy por ela:

`https://github.com/Lzdeveloperbr/Metrolist/releases/download/iphone/lanfy-altstore.json`

## Diferenças para o Android

- Playlists do Spotify entram pelo link delas ou por arquivo. Entrar na conta do Spotify para trazer tudo de uma vez só existe no Android.
- O app avisa quando sai uma versão nova, mas quem instala é o BariStore, o Sideloadly ou o SideStore.
