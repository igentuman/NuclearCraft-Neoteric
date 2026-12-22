package igentuman.nc.util;

import igentuman.nc.config.Client;
import igentuman.nc.config.Client.EnergyUnit;
import net.minecraft.world.level.block.entity.BlockEntity;
import igentuman.nc.handler.energy.LargeEnergyStorage;
import igentuman.nc.handler.energy.ElectricalPolicy;
import igentuman.nc.handler.energy.ElectricalAccess;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static igentuman.nc.NuclearCraft.rl;

/** Text helpers for translation components, formatting, and human-readable unit display. */
public class TextUtils
{
	public static MutableComponent __(String text, Object... pArgs)
	{
		return Component.translatable(text, pArgs);
	}

	public static MutableComponent applyFormat(Component component, ChatFormatting... color)
	{
		Style style = component.getStyle();
		for(ChatFormatting format : color)
			style = style.applyFormat(format);
		return component.copy().setStyle(style);
	}

	public static List<String> getBlockNames(String rawLine) {

		List<String> names = new ArrayList<>();
		String[] conditionParts = rawLine.split("=|-|>|<|\\^");
		String[] blocks = conditionParts[0].split("\\|");

		for(String code: blocks) {
			String id = code;
			if(!id.contains(":")) {
				ResourceLocation res = rl(id);
				Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(res);
				block.ifPresent(b -> names.add(b.getName().getString()));
			} else {
				names.add(convertToName(id.split(":")[1]));
			}
		}
		return names;
	}

	public static String numberFormat(double value)
	{
		String preffix = "";
		if(value < 1 && value > 0) {
			preffix = "0";
		}
		if(value > -1 && value < 0) {
			preffix = "0";
		}
		DecimalFormat df = new DecimalFormat("#.0");
		if (value == (int) value) {
			return String.valueOf((int)value);
		}
		return  preffix+df.format(value);
	}

	public static String numberFormat(String value)
	{
		return numberFormat(Double.parseDouble(value));
	}

	public static String roundFormat(double value)
	{
		if(Math.round(value) == 0) {
			return "0";
		}
		String preffix = "";
		if(value < 1 && value > 0) {
			preffix = "0";
		}
		if(value > -1 && value < 0) {
			preffix = "0";
		}
		DecimalFormat df = new DecimalFormat("#.0");
		if(preffix.isEmpty()) {
			df = new DecimalFormat("#");
		}

		if (value == (int) value) {
			return String.valueOf((int)value);
		}
		String formatted = preffix+df.format(value);
		if (formatted.equals("NaN")) {
			return "0";
		}
		return  preffix+df.format(value);
	}

	public static String scaledFormat(double value)
	{
		if(value >= 1000000000000D) {
			return numberFormat(value/1000000000000D)+" T";
		}
		if(value >= 1000000000) {
			return numberFormat(value/1000000000)+" G";
		}
		if(value >= 1000000) {
			return numberFormat(value/1000000)+" M";
		}
		if(value >= 1000) {
			return numberFormat(value/1000)+" k";
		}
		return numberFormat(value);
	}

	public static String convertToName(String key)
	{
		StringBuilder result = new StringBuilder();
		String[] parts = key.split("_|/");
		for(String l: parts) {
			if(l.isEmpty()) continue;
			if(result.length() == 0) {
				result = new StringBuilder(l.substring(0, 1).toUpperCase() + l.substring(1));
			} else {
				result.append(" ").append(l.substring(0, 1).toUpperCase()).append(l.substring(1));
			}
		}
		return applySpecialRules(result.toString());
	}

	public static String formatLiquid(int val)
	{
		if (val < 1000) {
			return val + " mB";
		}
		return TextUtils.numberFormat((double) val/1000)+" B";
	}

	public static String applySpecialRules(String val)
	{
		val = val.replace("Qnp", "QNP");
		val = val.replace("Rtg", "RTG");
		val = val.replace("Msr", "MSR");
		val = val.replace("Flibe", "FLiBe");
		val = val.replace("Hsla", "HSLA");
		if (!val.contains("Dust")) {
			val = val.replace("Du", "DU");
		}
		val = val.replace("Tbu", "TBU");
		val = val.replace("Bssco", "BSSCO");
		val = val.replace("Rf", "RF");
		return val;
	}

	public static String formatMass(long mass)
	{
		if(mass >= 1000000000000L) {
			return TextUtils.numberFormat(mass/1000000000000d)+" TT";
		}
		if(mass >= 1000000000) {
			return TextUtils.numberFormat(mass/1000000000d)+" GT";
		}
		if(mass >= 1000000) {
			return TextUtils.numberFormat(mass/1000000d)+" MT";
		}
		if(mass >= 1000) {
			return TextUtils.numberFormat(mass/1000d)+" kT";
		}
		return TextUtils.numberFormat(mass)+" T";
	}

	public static String formatEnergy(long energy) {
		return formatElectrical(energy, false, ElectricalAccess.display());
	}

	public static String formatEnergyRate(double energy) {
		return formatElectrical(energy, true, ElectricalAccess.display());
	}

	public static boolean showsEu(ElectricalPolicy policy) {
		return switch (policy.mode()) {
			case FE, DISABLED -> false;
			case EU -> true;
			case BOTH -> Client.preferredEnergyUnit == EnergyUnit.EU;
		};
	}

	public static String formatElectrical(double energy, boolean rate, ElectricalPolicy policy) {
		String suffix = rate ? "/t" : "";
		return showsEu(policy) ? formatElectricalUnit(energy / policy.fePerEu(), "EU" + suffix)
				: formatElectricalUnit(energy, "FE" + suffix);
	}

	public static List<Component> electricalDetails(BlockEntity block, LargeEnergyStorage storage) {
		var policy = ElectricalAccess.display();
		if (!showsEu(policy) || storage == null) return List.of();
		var tier = ElectricalAccess.tier(policy, block);
		long limit = policy.limit(tier);
		long input = Math.min(storage.insertionLimit() / policy.fePerEu(), limit);
		long output = Math.min(storage.extractionLimit() / policy.fePerEu(), limit);
		return List.of(electricalTier(tier), Component.translatable("tooltip.nuclearcraft.eu_io",
				formatElectricalUnit(input, "EU/t"), formatElectricalUnit(output, "EU/t")));
	}

	public static Component electricalTier(ElectricalPolicy.Tier tier) {
		var policy = ElectricalAccess.display();
		String label = tier == ElectricalPolicy.Tier.SUPERCONDUCTOR ? "SV" : tier.name();
		return Component.translatable("tooltip.nuclearcraft.eu_tier", label,
				formatElectricalUnit(policy.limit(tier), "EU/t")).withStyle(ChatFormatting.AQUA);
	}

	public static String formatElectricalUnit(double amount, String unit) {
		double magnitude = Math.abs(amount);
		if (magnitude >= 1e12) return numberFormat(amount / 1e12) + " T" + unit;
		if (magnitude >= 1e9) return numberFormat(amount / 1e9) + " G" + unit;
		if (magnitude >= 1e6) return numberFormat(amount / 1e6) + " M" + unit;
		if (magnitude >= 1e3) return numberFormat(amount / 1e3) + " k" + unit;
		return new DecimalFormat("0.###").format(amount) + " " + unit;
	}

	public static String formatParticleEnergy(long energyKeV)
	{
		double magnitude = Math.abs((double) energyKeV);
		if (magnitude >= 1_000_000_000D) {
			return numberFormat(energyKeV / 1_000_000_000D) + " TeV";
		}
		if (magnitude >= 1_000_000D) {
			return numberFormat(energyKeV / 1_000_000D) + " GeV";
		}
		if (magnitude >= 1_000D) {
			return numberFormat(energyKeV / 1_000D) + " MeV";
		}
		return numberFormat(energyKeV) + " keV";
	}

	public static String formatRads(long radiation) {
		if(radiation >= 1000000) {
			return String.format(Locale.US,"%.2f", (float)radiation/1000000)+" Rad";
		}
		if(radiation >= 1000) {
			return String.format(Locale.US,"%.2f", (float)radiation/1000)+" mRad";
		}
		return String.format(Locale.US,"%.2f", (float)radiation)+" uRad";
	}

	public static String formatHeat(double value) {
		if(value >= 1000000000) {
			return TextUtils.numberFormat(value/1000000000d)+" GH";
		}
		if(value >= 1000000) {
			return TextUtils.numberFormat(value/1000000d)+" MH";
		}
		if(value >= 1000) {
			return TextUtils.numberFormat(value/1000d)+" kH";
		}
		return TextUtils.numberFormat(value)+" H";
	}

	public static String formatTime(int time) {
		if (time < 60) {
			return time + "s";
		}
		if (time < 3600) {
			int minutes = time / 60;
			int seconds = time % 60;
			return seconds > 0 ? minutes + "m " + seconds + "s" : minutes + "m";
		}
		int hours = time / 3600;
		int minutes = (time % 3600) / 60;
		int seconds = time % 60;
		String result = hours + "h";
		if (minutes > 0) result += " " + minutes + "m";
		if (seconds > 0) result += " " + seconds + "s";
		return result;
	}
}
