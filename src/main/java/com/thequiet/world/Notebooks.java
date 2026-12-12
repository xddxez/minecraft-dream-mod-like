package com.thequiet.world;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** What the maze's chests hold: junk, and sometimes the notebook of someone who got lost before you. */
public final class Notebooks {
    private Notebooks() {}

    private static final String[] NOTES = {
            "woke up on planks. no idea how long I slept. there is no outside.",
            "the walls moved again. the hallway I came through is a wall now. I was sure.",
            "don't trust the lit rooms. you feel safe in them. that's the point.",
            "he opens doors now. he closes them behind him, politely.",
            "the closets with the iron doors are safe. press the button. don't breathe.",
            "when the lights go out, count to fifteen. some of them don't come back.",
            "the stairs go up to a room of closets. nothing else. why would anyone build that.",
            "found a chest full of sticks and string. someone is leaving these for us. or someone was.",
            "I keep hearing footsteps on the planks. slow. always slow. until they aren't.",
            "he is slow until he isn't.",
            "I tried to sleep in one of the beds. there are monsters nearby, it said. there is nothing nearby.",
            "lava means close. I don't know close to what.",
            "don't look down into the holes. I dropped a torch once. it never landed.",
            "the big rooms are the worst. nothing in them. nothing at all. who needs a room this big.",
            "I mark the walls but the marks are gone when I come back. or the walls are.",
            "there is a lever somewhere. there has to be. why else build a door that locks.",
            "someone joined the game. there is nobody else here.",
            "he doesn't run when you watch him. I think. I didn't watch long.",
            "the doors. so many doors. a hallway of nothing but doors.",
            "every half a minute something changes. I can feel it in my teeth.",
            "the room I left the furnace burning in is dark now. it was lit before. it was.",
            "I wrote this so the next one knows. hello, next one.",
            "if you read this: I went west. if there is no second note, don't go west.",
            "I counted the doors on one hallway. 22. I counted again. 23.",
            "he has no face. he has no face. he has no face.",
            "the hunger stopped. I haven't eaten in days and I'm not hungry. that is worse.",
            "five minutes. that's all you get before he comes. I don't know how I know that.",
            "the timer stopped at zero and something said it joined. I didn't see anyone.",
            "I heard him on the other side of the iron door. he just stood there. then he walked away.",
            "the dark rooms are dark on purpose.",
            "stay away from the edges. the floor just stops.",
            "I'm not lost. I know exactly where I am. I just can't leave.",
    };

    private static final String[] TITLES = {"notebook", "notes", "read this", "day ?", "for the next one", "dont", "map (no)"};
    private static final String[] AUTHORS = {"", "m", "?", "J.", "me", "anon", "S"};

    public static ItemStack notebook(Random r) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("title", TITLES[r.nextInt(TITLES.length)]);
        tag.setString("author", AUTHORS[r.nextInt(AUTHORS.length)]);
        tag.setBoolean("resolved", true);
        tag.setInteger("generation", 3); // "tattered"
        NBTTagList pages = new NBTTagList();
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < NOTES.length; i++) order.add(i);
        Collections.shuffle(order, r);
        int count = 2 + r.nextInt(3);
        int day = 2 + r.nextInt(60);
        for (int k = 0; k < count; k++) {
            String text = "day " + day + ".\n\n" + NOTES[order.get(k)];
            day += 1 + r.nextInt(4);
            pages.appendTag(new NBTTagString(ITextComponent.Serializer.componentToJson(new TextComponentString(text))));
        }
        if (r.nextInt(3) == 0) {
            pages.appendTag(new NBTTagString(ITextComponent.Serializer.componentToJson(
                    new TextComponentString("day " + day + ".\n\n" + "I can hear him"))));
        }
        tag.setTag("pages", pages);
        book.setTagCompound(tag);
        return book;
    }

    private static final Item[] JUNK = {
            Items.STICK, Items.STRING, Items.BONE, Items.ROTTEN_FLESH, Items.PAPER, Items.FLINT,
            Items.WHEAT_SEEDS, Items.COAL, Items.BOWL, Items.FEATHER, Items.CLAY_BALL, Items.LEATHER,
            Items.IRON_NUGGET, Items.ARROW, Items.POISONOUS_POTATO,
            Item.getItemFromBlock(Blocks.DEADBUSH), Item.getItemFromBlock(Blocks.WEB)
    };

    public static void fillWithJunk(TileEntityChest chest, Random r) {
        int n = 1 + r.nextInt(6);
        for (int k = 0; k < n; k++) {
            ItemStack s;
            if (r.nextInt(14) == 0) {
                s = new ItemStack(Items.WOODEN_PICKAXE);
                s.setItemDamage(40 + r.nextInt(18));
            } else {
                s = new ItemStack(JUNK[r.nextInt(JUNK.length)], 1 + r.nextInt(4));
            }
            chest.setInventorySlotContents(r.nextInt(chest.getSizeInventory()), s);
        }
    }

    public static void fillWithNotebook(TileEntityChest chest, Random r) {
        if (r.nextBoolean()) fillWithJunk(chest, r);
        chest.setInventorySlotContents(r.nextInt(chest.getSizeInventory()), notebook(r));
    }
}
