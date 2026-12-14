package name.modid.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.11 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
//?} else {
/*import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
*///?}
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Page de parametres du mod.
 * Colonne principale : recherche et liste des joueurs a afficher (coches en haut, autres en bas).
 * Colonne de droite : reglages existants (tetes, noms, partage de position).
 */
public class ConfigScreen extends Screen {
    private final Screen ecranPrecedent; // Pour pouvoir retourner sur la carte en quittant

    // Mise en page
    private static final int MARGE = 10;
    private static final int LARGEUR_DROITE_MAX = 180;
    private static final int LARGEUR_DROITE_MIN = 110;
    private static final int LARGEUR_BOUTON_AUTRES = 170;
    private static final int LARGEUR_RECHERCHE_MIN = 120;
    private static final int Y_ENTETES = 26; // Titres des colonnes
    private static final int Y_WIDGETS = 38; // Premiere ligne de widgets
    private static final int Y_CONFIDENTIALITE = 92; // Titre de la section confidentialite (colonne de droite)
    private static final int HAUTEUR_LIGNE = 20;
    private static final int HAUTEUR_ENTETE = 14;
    private static final int TAILLE_TETE = 16;
    private static final int TAILLE_CASE = 12;

    private EditBox barreRecherche;
    private String recherche = "";

    // Colonne de droite (calculee selon la taille de l'ecran)
    private int droiteX, largeurDroite;
    // Texte d'aide renvoye a la ligne selon la largeur disponible
    private List<net.minecraft.util.FormattedCharSequence> lignesAide = new ArrayList<>();
    private int aideY;

    // Zone de la liste des joueurs
    private int listeX, listeY, listeLargeur, listeHauteur;
    private double defilement = 0;

    /** Une ligne de la liste : soit un entete de section, soit un joueur. */
    private static class Ligne {
        final Component entete;
        final UUID uuid;
        final String pseudo;
        final Identifier peau;
        final boolean enLigne;

        Ligne(Component entete) {
            this.entete = entete;
            this.uuid = null;
            this.pseudo = null;
            this.peau = null;
            this.enLigne = false;
        }

        Ligne(UUID uuid, String pseudo, Identifier peau, boolean enLigne) {
            this.entete = null;
            this.uuid = uuid;
            this.pseudo = pseudo;
            this.peau = peau;
            this.enLigne = enLigne;
        }

        int hauteur() {
            return entete != null ? HAUTEUR_ENTETE : HAUTEUR_LIGNE;
        }
    }

    private final List<Ligne> lignes = new ArrayList<>();

    public ConfigScreen(Screen ecranPrecedent) {
        // Le jeu ira chercher le texte en anglais ou en français selon les paramètres du joueur
        super(Component.translatable("gui.xaeroheadtracker.title"));
        this.ecranPrecedent = ecranPrecedent;
    }

    @Override
    protected void init() {
        // Colonne de droite : environ 38% de l'ecran, bornee entre un minimum et un maximum
        this.largeurDroite = Math.max(LARGEUR_DROITE_MIN, Math.min(LARGEUR_DROITE_MAX, (int) (this.width * 0.38)));
        this.droiteX = this.width - MARGE - largeurDroite;
        int principaleLargeur = droiteX - MARGE * 2;

        // Colonne principale : barre de recherche + bouton "Afficher les autres joueurs"
        // Sur un petit ecran, le bouton passe sous la barre de recherche au lieu d'etre a cote
        boolean empile = principaleLargeur - LARGEUR_BOUTON_AUTRES - 4 < LARGEUR_RECHERCHE_MIN;
        int largeurBoutonAutres = empile ? principaleLargeur : LARGEUR_BOUTON_AUTRES;
        int largeurRecherche = empile ? principaleLargeur : principaleLargeur - largeurBoutonAutres - 4;
        int boutonAutresX = empile ? MARGE : MARGE + largeurRecherche + 4;
        int boutonAutresY = empile ? Y_WIDGETS + 24 : Y_WIDGETS;
        this.barreRecherche = new EditBox(this.font, MARGE, Y_WIDGETS, largeurRecherche, 20, Component.translatable("gui.xaeroheadtracker.search"));
        this.barreRecherche.setHint(Component.translatable("gui.xaeroheadtracker.search"));
        this.barreRecherche.setValue(this.recherche);
        this.barreRecherche.setResponder(texte -> {
            this.recherche = texte;
            this.defilement = 0;
            reconstruireLignes();
        });
        this.addRenderableWidget(this.barreRecherche);

        this.addRenderableWidget(
                Button.builder(getTexteBoutonAutres(), bouton -> {
                            PlayerVisibilityConfig.INSTANCE.definirAfficherAutres(!PlayerVisibilityConfig.INSTANCE.getAfficherAutres());
                            bouton.setMessage(getTexteBoutonAutres());
                            reconstruireLignes(); // Le titre de la section du bas depend de ce reglage
                        })
                        .bounds(boutonAutresX, boutonAutresY, largeurBoutonAutres, 20)
                        .tooltip(Tooltip.create(Component.translatable("gui.xaeroheadtracker.show_others.tooltip")))
                        .build()
        );

        // Ligne d'aide sous la recherche, puis la liste
        this.listeX = MARGE;
        this.aideY = boutonAutresY + 25;
        this.lignesAide = this.font.split(Component.translatable(PlayerVisibilityConfig.INSTANCE.getPartageTous()
                ? "gui.xaeroheadtracker.help"
                : "gui.xaeroheadtracker.help_share"), principaleLargeur);
        this.listeY = aideY + lignesAide.size() * 10 + 3;
        this.listeLargeur = principaleLargeur;
        this.listeHauteur = this.height - this.listeY - MARGE;

        // Colonne de droite : reglages existants, regroupes par theme
        int y = Y_WIDGETS;

        // Bouton 1 : Activer/Désactiver les Têtes
        this.addRenderableWidget(
                Button.builder(getTexteBoutonTetes(), bouton -> {
                            ModConfig.INSTANCE.showHeads = !ModConfig.INSTANCE.showHeads; // On inverse la valeur
                            ModConfig.INSTANCE.sauvegarder(); // On sauvegarde dans le JSON
                            bouton.setMessage(getTexteBoutonTetes()); // On met à jour le texte
                        })
                        .bounds(droiteX, y, largeurDroite, 20)
                        .tooltip(Tooltip.create(Component.translatable("gui.xaeroheadtracker.heads.tooltip")))
                        .build()
        );

        // Bouton 2 : Activer/Désactiver les Noms
        this.addRenderableWidget(
                Button.builder(getTexteBoutonNoms(), bouton -> {
                            ModConfig.INSTANCE.showNames = !ModConfig.INSTANCE.showNames;
                            ModConfig.INSTANCE.sauvegarder();
                            bouton.setMessage(getTexteBoutonNoms());
                        })
                        .bounds(droiteX, y + 24, largeurDroite, 20)
                        .tooltip(Tooltip.create(Component.translatable("gui.xaeroheadtracker.names.tooltip")))
                        .build()
        );

        // Bouton 3 : Partager ma position (OUI/NON)
        this.addRenderableWidget(
                Button.builder(getTexteBoutonPartage(), bouton -> {
                            PlayerVisibilityConfig.INSTANCE.definirPartage(!PlayerVisibilityConfig.INSTANCE.getPartage());
                            bouton.setMessage(getTexteBoutonPartage());

                            // On envoie instantanément la nouvelle décision au serveur !
                            XaeroHeadTrackerClient.envoyerPartage();
                        })
                        .bounds(droiteX, Y_CONFIDENTIALITE + 12, largeurDroite, 20)
                        .tooltip(Tooltip.create(Component.translatable("gui.xaeroheadtracker.share.tooltip")))
                        .build()
        );

        // Bouton 4 : avec qui. Il reste actif quand le partage est coupé, pour quitter "Tout le monde" sans rien diffuser
        this.addRenderableWidget(
                Button.builder(getTexteBoutonAudience(), bouton -> {
                            PlayerVisibilityConfig.INSTANCE.definirPartageTous(!PlayerVisibilityConfig.INSTANCE.getPartageTous());
                            XaeroHeadTrackerClient.envoyerPartage();
                            this.rebuildWidgets(); // Le texte d'aide et les cases de la liste dependent de ce reglage
                        })
                        .bounds(droiteX, Y_CONFIDENTIALITE + 36, largeurDroite, 20)
                        .tooltip(Tooltip.create(Component.translatable("gui.xaeroheadtracker.share_with.tooltip")))
                        .build()
        );

        // Bouton Retour, en bas de la colonne de droite
        this.addRenderableWidget(
                Button.builder(Component.translatable("gui.xaeroheadtracker.back"), bouton -> {
                            this.minecraft.gui.setScreen(this.ecranPrecedent); // On ferme le menu
                        })
                        .bounds(droiteX, this.height - MARGE - 20, largeurDroite, 20)
                        .build()
        );

        reconstruireLignes();
    }

    /**
     * Construit la liste des joueurs connus : en ligne, vus pendant la session (carte) et coches hors ligne.
     * Les joueurs coches sont places en haut, les autres en bas, chaque section triee par pseudo.
     */
    private void reconstruireLignes() {
        lignes.clear();
        Map<UUID, Ligne> joueurs = new LinkedHashMap<>();
        UUID monUuid = this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.getUUID() : null;
        long maintenant = System.currentTimeMillis();

        // 1. Joueurs en ligne sur le serveur
        if (this.minecraft != null && this.minecraft.getConnection() != null) {
            for (PlayerInfo info : this.minecraft.getConnection().getOnlinePlayers()) {
                UUID uuid = info.getProfile().id();
                if (uuid == null || uuid.equals(monUuid)) {
                    continue;
                }
                joueurs.put(uuid, new Ligne(uuid, info.getProfile().name(), info.getSkin().body().texturePath(), true));
            }
        }

        // 2. Joueurs vus sur la carte pendant la session (dont ceux deconnectes recemment)
        for (Map.Entry<String, XaeroHeadTrackerClient.PositionData> entree : XaeroHeadTrackerClient.positionsJoueurs.entrySet()) {
            XaeroHeadTrackerClient.PositionData pos = entree.getValue();
            if (pos.uuid == null || pos.uuid.equals(monUuid) || joueurs.containsKey(pos.uuid)) {
                continue;
            }
            boolean enLigne = maintenant - pos.timestamp <= 4000;
            joueurs.put(pos.uuid, new Ligne(pos.uuid, entree.getKey(), pos.texturePeau, enLigne));
        }

        // 3. Joueurs coches mais absents (hors ligne)
        for (UUID uuid : PlayerVisibilityConfig.INSTANCE.getJoueursCoches()) {
            if (joueurs.containsKey(uuid)) {
                continue;
            }
            String pseudo = PlayerVisibilityConfig.INSTANCE.getPseudoConnu(uuid);
            joueurs.put(uuid, new Ligne(uuid, pseudo != null ? pseudo : uuid.toString(), null, false));
        }

        // 4. Joueurs autorises a me voir mais absents : il faut pouvoir les retirer de la liste
        for (UUID uuid : PlayerVisibilityConfig.INSTANCE.getJoueursPartage()) {
            if (joueurs.containsKey(uuid)) {
                continue;
            }
            String pseudo = PlayerVisibilityConfig.INSTANCE.getPseudoConnu(uuid);
            joueurs.put(uuid, new Ligne(uuid, pseudo != null ? pseudo : uuid.toString(), null, false));
        }

        // Filtre de recherche et repartition en deux sections
        String filtre = recherche.trim().toLowerCase(Locale.ROOT);
        List<Ligne> coches = new ArrayList<>();
        List<Ligne> autres = new ArrayList<>();
        for (Ligne l : joueurs.values()) {
            if (!filtre.isEmpty() && !l.pseudo.toLowerCase(Locale.ROOT).contains(filtre)) {
                continue;
            }
            if (PlayerVisibilityConfig.INSTANCE.estCoche(l.uuid)) {
                coches.add(l);
            } else {
                autres.add(l);
            }
        }
        coches.sort((a, b) -> a.pseudo.compareToIgnoreCase(b.pseudo));
        autres.sort((a, b) -> a.pseudo.compareToIgnoreCase(b.pseudo));

        lignes.add(new Ligne(Component.translatable("gui.xaeroheadtracker.section_shown", coches.size())));
        lignes.addAll(coches);
        lignes.add(new Ligne(Component.translatable(PlayerVisibilityConfig.INSTANCE.getAfficherAutres()
                ? "gui.xaeroheadtracker.section_others_shown"
                : "gui.xaeroheadtracker.section_others_hidden", autres.size())));
        lignes.addAll(autres);

        limiterDefilement();
    }

    private int hauteurTotale() {
        int total = 0;
        for (Ligne l : lignes) {
            total += l.hauteur();
        }
        return total;
    }

    private void limiterDefilement() {
        double max = Math.max(0, hauteurTotale() - listeHauteur);
        defilement = Math.max(0, Math.min(defilement, max));
    }

    @Override
    //? if >=1.21.11 {
    public boolean keyPressed(KeyEvent event) {
    //?} else {
    /*public boolean keyPressed(int touche, int scancode, int modificateurs) {
    *///?}
        // La touche des reglages les referme aussi, sauf pendant la saisie dans la recherche
        //? if >=1.21.11 {
        if (!barreRecherche.isFocused() && XaeroHeadTrackerClient.toucheParametres.matches(event)) {
        //?} else {
        /*if (!barreRecherche.isFocused() && XaeroHeadTrackerClient.toucheParametres.matches(touche, scancode)) {
        *///?}
            onClose();
            return true;
        }
        //? if >=1.21.11 {
        return super.keyPressed(event);
        //?} else {
        /*return super.keyPressed(touche, scancode, modificateurs);
        *///?}
    }

    @Override
    public void onClose() {
        // Echap revient a la carte au lieu de tout fermer
        this.minecraft.gui.setScreen(this.ecranPrecedent);
    }

    @Override
    //? if >=26.4 {
    /*public void extractBackground(GuiGraphicsExtractor graphics) {
    *///?} else {
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    //?}
        // Avec la carte derriere, on dessine notre propre voile (pas de flou)
        if (ecranPrecedent == null) {
            //? if >=26.4 {
            /*super.extractBackground(graphics);
            *///?} else {
            super.extractBackground(graphics, mouseX, mouseY, partialTick);
            //?}
        }
    }

    @Override
    //? if >=26.4 {
    /*public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX(), mouseY = graphics.mouseY();
    *///?} else {
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    //?}
        if (ecranPrecedent != null) {
            // La carte reste visible derriere, comme pour les ecrans de Xaero ; souris hors ecran pour qu'elle ne reagisse pas
            //? if >=26.4 {
            /*graphics.extractWithoutMouse(() -> ecranPrecedent.extractRenderState(graphics));
            *///?} else {
            ecranPrecedent.extractRenderState(graphics, -1, -1, partialTick);
            //?}
            //? if <1.21.11 {
            /*// La fleche du joueur ecrit dans le tampon de profondeur : on le vide pour que notre voile passe devant
            graphics.flush();
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            *///?}
            graphics.fill(0, 0, this.width, this.height, 0x90000000);
        }
        //? if >=26.4 {
        /*super.extractRenderState(graphics);
        *///?} else {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        //?}

        // Titre
        graphics.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);

        // Titres des colonnes et des sections
        graphics.text(this.font, Component.translatable("gui.xaeroheadtracker.header_players"), MARGE, Y_ENTETES, 0xFFFFFF55);
        graphics.text(this.font, Component.translatable("gui.xaeroheadtracker.header_display"), droiteX, Y_ENTETES, 0xFFFFFF55);
        graphics.text(this.font, Component.translatable("gui.xaeroheadtracker.header_privacy"), droiteX, Y_CONFIDENTIALITE, 0xFFFFFF55);

        // Texte d'aide sous la recherche (sur plusieurs lignes si besoin)
        for (int i = 0; i < lignesAide.size(); i++) {
            graphics.text(this.font, lignesAide.get(i), MARGE, aideY + i * 10, 0xFFAAAAAA);
        }

        // Fond de la liste
        graphics.fill(listeX, listeY, listeX + listeLargeur, listeY + listeHauteur, 0x80000000);

        graphics.enableScissor(listeX, listeY, listeX + listeLargeur, listeY + listeHauteur);
        int y = listeY - (int) defilement;
        for (Ligne l : lignes) {
            int h = l.hauteur();
            if (y + h >= listeY && y <= listeY + listeHauteur) {
                if (l.entete != null) {
                    graphics.text(this.font, l.entete, listeX + 4, y + 3, 0xFFFFFF55);
                } else {
                    dessinerJoueur(graphics, l, y, mouseX, mouseY);
                }
            }
            y += h;
        }
        graphics.disableScissor();

        // Message si aucun joueur ne correspond
        if (lignes.size() <= 2) {
            graphics.centeredText(this.font, Component.translatable("gui.xaeroheadtracker.no_players"),
                    listeX + listeLargeur / 2, listeY + listeHauteur / 2, 0xFFAAAAAA);
        }
    }

    private void dessinerJoueur(GuiGraphicsExtractor graphics, Ligne l, int y, int mouseX, int mouseY) {
        boolean survol = mouseX >= listeX && mouseX < listeX + listeLargeur
                && mouseY >= y && mouseY < y + HAUTEUR_LIGNE
                && mouseY >= listeY && mouseY < listeY + listeHauteur;
        if (survol) {
            graphics.fill(listeX, y, listeX + listeLargeur, y + HAUTEUR_LIGNE, 0x30FFFFFF);
        }

        // Tete a gauche (visage + calque du chapeau)
        Identifier peau = l.peau != null ? l.peau : DefaultPlayerSkin.get(l.uuid).body().texturePath();
        int teteX = listeX + 4;
        int teteY = y + (HAUTEUR_LIGNE - TAILLE_TETE) / 2;
        //? if >=1.21.11 {
        graphics.blit(RenderPipelines.GUI_TEXTURED, peau, teteX, teteY, 8.0F, 8.0F, TAILLE_TETE, TAILLE_TETE, 8, 8, 64, 64);
        graphics.blit(RenderPipelines.GUI_TEXTURED, peau, teteX, teteY, 40.0F, 8.0F, TAILLE_TETE, TAILLE_TETE, 8, 8, 64, 64);
        //?} else {
        /*graphics.blit(peau, teteX, teteY, TAILLE_TETE, TAILLE_TETE, 8.0F, 8.0F, 8, 8, 64, 64);
        graphics.blit(peau, teteX, teteY, TAILLE_TETE, TAILLE_TETE, 40.0F, 8.0F, 8, 8, 64, 64);
        *///?}

        // Pseudo (gris si hors ligne)
        int couleur = l.enLigne ? 0xFFFFFFFF : 0xFF808080;
        graphics.text(this.font, l.pseudo, teteX + TAILLE_TETE + 6, y + (HAUTEUR_LIGNE - 8) / 2, couleur);

        // Case a cocher a droite
        int caseX = listeX + listeLargeur - TAILLE_CASE - 6;
        int caseY = y + (HAUTEUR_LIGNE - TAILLE_CASE) / 2;
        dessinerCase(graphics, caseX, caseY, PlayerVisibilityConfig.INSTANCE.estCoche(l.uuid), 0xFF55FF55,
                survol, mouseX, mouseY, "gui.xaeroheadtracker.show_box.tooltip");

        // Case de partage a sa gauche, seulement quand on partage avec des joueurs choisis
        if (!PlayerVisibilityConfig.INSTANCE.getPartageTous()) {
            dessinerCase(graphics, casePartageX(), caseY, PlayerVisibilityConfig.INSTANCE.estPartageAvec(l.uuid), 0xFF55AAFF,
                    survol, mouseX, mouseY, "gui.xaeroheadtracker.share_box.tooltip");
        }
    }

    private void dessinerCase(GuiGraphicsExtractor graphics, int x, int y, boolean cochee, int couleur,
                              boolean ligneSurvolee, int mouseX, int mouseY, String infobulle) {
        boolean survol = ligneSurvolee && mouseX >= x && mouseX < x + TAILLE_CASE && mouseY >= y && mouseY < y + TAILLE_CASE;
        graphics.fill(x, y, x + TAILLE_CASE, y + TAILLE_CASE, survol ? 0xFFFFFFFF : 0xFFA0A0A0);
        graphics.fill(x + 1, y + 1, x + TAILLE_CASE - 1, y + TAILLE_CASE - 1, 0xFF202020);
        if (cochee) {
            graphics.fill(x + 3, y + 3, x + TAILLE_CASE - 3, y + TAILLE_CASE - 3, couleur);
        }
        if (survol) {
            //? if >=1.21.11 {
            graphics.setTooltipForNextFrame(this.font, Component.translatable(infobulle), mouseX, mouseY);
            //?} else {
            /*this.setTooltipForNextRenderPass(Component.translatable(infobulle));
            *///?}
        }
    }

    private int casePartageX() {
        return listeX + listeLargeur - TAILLE_CASE * 2 - 14;
    }

    @Override
    //? if >=1.21.11 {
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
    //?} else {
    /*public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
    *///?}
            return true;
        }
        //? if >=1.21.11 {
        double mx = event.x();
        double my = event.y();
        //?}
        if (mx < listeX || mx >= listeX + listeLargeur || my < listeY || my >= listeY + listeHauteur) {
            return false;
        }

        // Clic sur une ligne de joueur : on coche ou decoche
        int y = listeY - (int) defilement;
        for (Ligne l : lignes) {
            int h = l.hauteur();
            if (my >= y && my < y + h) {
                if (l.uuid != null) {
                    // Clic sur la case de partage : le reste de la ligne continue de cocher l'affichage
                    if (!PlayerVisibilityConfig.INSTANCE.getPartageTous()
                            && mx >= casePartageX() - 3 && mx < casePartageX() + TAILLE_CASE + 3) {
                        PlayerVisibilityConfig.INSTANCE.definirPartageAvec(l.uuid, l.pseudo, !PlayerVisibilityConfig.INSTANCE.estPartageAvec(l.uuid));
                        XaeroHeadTrackerClient.envoyerAudience();
                        return true;
                    }
                    boolean coche = PlayerVisibilityConfig.INSTANCE.estCoche(l.uuid);
                    PlayerVisibilityConfig.INSTANCE.definirCoche(l.uuid, l.pseudo, !coche);
                    reconstruireLignes();
                    return true;
                }
                return false;
            }
            y += h;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= listeX && mouseX < listeX + listeLargeur && mouseY >= listeY && mouseY < listeY + listeHauteur) {
            defilement -= scrollY * HAUTEUR_LIGNE;
            limiterDefilement();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private Component getTexteBoutonAutres() {
        Component etat = PlayerVisibilityConfig.INSTANCE.getAfficherAutres()
                ? Component.literal("§a").append(Component.translatable("gui.xaeroheadtracker.yes"))
                : Component.literal("§c").append(Component.translatable("gui.xaeroheadtracker.no"));
        return Component.translatable("gui.xaeroheadtracker.show_others").append(etat);
    }

    private Component getTexteBoutonTetes() {
        Component etat = ModConfig.INSTANCE.showHeads
                ? Component.literal("§a").append(Component.translatable("gui.xaeroheadtracker.yes"))
                : Component.literal("§c").append(Component.translatable("gui.xaeroheadtracker.no"));
        return Component.translatable("gui.xaeroheadtracker.heads").append(etat);
    }

    private Component getTexteBoutonNoms() {
        Component etat = ModConfig.INSTANCE.showNames
                ? Component.literal("§a").append(Component.translatable("gui.xaeroheadtracker.yes"))
                : Component.literal("§c").append(Component.translatable("gui.xaeroheadtracker.no"));
        return Component.translatable("gui.xaeroheadtracker.names").append(etat);
    }

    private Component getTexteBoutonAudience() {
        Component etat = PlayerVisibilityConfig.INSTANCE.getPartageTous()
                ? Component.literal("§e").append(Component.translatable("gui.xaeroheadtracker.share_with.everyone"))
                : Component.literal("§a").append(Component.translatable("gui.xaeroheadtracker.share_with.selected"));
        return Component.translatable("gui.xaeroheadtracker.share_with").append(etat);
    }

    private Component getTexteBoutonPartage() {
        Component etat = PlayerVisibilityConfig.INSTANCE.getPartage()
                ? Component.literal("§a").append(Component.translatable("gui.xaeroheadtracker.yes"))
                : Component.literal("§c").append(Component.translatable("gui.xaeroheadtracker.no"));
        return Component.translatable("gui.xaeroheadtracker.share").append(etat);
    }
}
