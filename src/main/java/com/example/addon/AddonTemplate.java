package com.example.addon;

import com.example.addon.commands.CommandExample;
import com.example.addon.hud.HudExample;
import com.example.addon.modules.ArmorAlert;
import com.example.addon.modules.AutoSorter;
import com.example.addon.modules.AutoTrader;
import com.example.addon.modules.AutoReply;
import com.example.addon.modules.AutoWither;
import com.example.addon.modules.ContainerSearch;
import com.example.addon.modules.Hitmarkers;
import com.example.addon.modules.ExtraCraft;
import com.example.addon.modules.CryptMessage;
import com.example.addon.modules.ModuleExample;
import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.commands.Commands;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudGroup;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import org.slf4j.Logger;

public class AddonTemplate extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();
    public static final Category CATEGORY = new Category("Borasisi-Pabu");
    public static final HudGroup HUD_GROUP = new HudGroup("Borasisi-Pabu");

    @Override
    public void onInitialize() {
        LOG.info("Initializing Borasisi-Pabu-Addon by HACKPATATO");

        // Modules
        Modules.get().add(new ModuleExample());
        Modules.get().add(new AutoSorter());
        Modules.get().add(new AutoTrader());
        Modules.get().add(new CryptMessage());
        Modules.get().add(new AutoReply());
        Modules.get().add(new ArmorAlert());
        Modules.get().add(new AutoWither());
        Modules.get().add(new ContainerSearch());
        Modules.get().add(new Hitmarkers());
        Modules.get().add(new ExtraCraft());

        // Commands
        Commands.add(new CommandExample());

        // HUD
        Hud.get().register(HudExample.INFO);
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.example.addon";
    }

    @Override
    public GithubRepo getRepo() {
        return new GithubRepo("hackpatato", "Borasisi-Pabu-addon");
    }
}
