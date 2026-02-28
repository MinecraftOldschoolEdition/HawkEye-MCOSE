package uk.co.oliwali.HawkEye.entry;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.Material;

import uk.co.oliwali.HawkEye.DataType;
import uk.co.oliwali.HawkEye.util.BlockUtil;

/**
 * Represents a block-type entry in the database
 * Rollbacks will set the block to the data value
 * @author oliverw92
 */
public class BlockEntry extends DataEntry {

	public BlockEntry() { }

	public BlockEntry(String player, DataType type, Block block) {
		setInfo(player, type, block.getLocation());
		data = BlockUtil.getBlockString(block);
	}
	public BlockEntry(Player player, DataType type, Block block) {
		setInfo(player, type, block.getLocation());
		data = BlockUtil.getBlockString(block);
	}

	@Override
	public String getStringData() {
		return BlockUtil.getBlockStringName(data);
	}

	@Override
	public boolean rollback(Block block) {
		if (type == DataType.BLOCK_BURN)
			extinguishNearbyFire(block);
		BlockUtil.setBlockString(block, data);
		return true;
	}

	@Override
	public boolean rollbackPlayer(Block block, Player player) {
		if (type == DataType.BLOCK_BURN)
			sendExtinguishPreview(block, player);
		player.sendBlockChange(block.getLocation(), BlockUtil.getIdFromString(data), BlockUtil.getDataFromString(data));
		return true;
	}

	@Override
	public boolean rebuild(Block block) {
		if (data == null) return false;
		else block.setTypeId(0);
		return true;
	}

	private void extinguishNearbyFire(Block block) {
		int[][] offsets = new int[][]{
				{0, 0, 0},
				{1, 0, 0},
				{-1, 0, 0},
				{0, 1, 0},
				{0, -1, 0},
				{0, 0, 1},
				{0, 0, -1}
		};
		for (int i = 0; i < offsets.length; i++) {
			Block relative = block.getRelative(offsets[i][0], offsets[i][1], offsets[i][2]);
			if (relative.getType() == Material.FIRE)
				relative.setType(Material.AIR);
		}
	}

	private void sendExtinguishPreview(Block block, Player player) {
		int[][] offsets = new int[][]{
				{0, 0, 0},
				{1, 0, 0},
				{-1, 0, 0},
				{0, 1, 0},
				{0, -1, 0},
				{0, 0, 1},
				{0, 0, -1}
		};
		for (int i = 0; i < offsets.length; i++) {
			Block relative = block.getRelative(offsets[i][0], offsets[i][1], offsets[i][2]);
			if (relative.getType() == Material.FIRE)
				player.sendBlockChange(relative.getLocation(), Material.AIR, (byte)0);
		}
	}

}
