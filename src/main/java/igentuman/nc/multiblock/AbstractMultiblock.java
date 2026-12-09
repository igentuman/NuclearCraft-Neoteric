package igentuman.nc.multiblock;

import igentuman.api.nc.multiblock.MultiblockAttachable;
import igentuman.api.nc.multiblock.Multiblock;
import igentuman.api.nc.multiblock.MultiblockController;
import igentuman.nc.block.entity.MultiblockPortBE;
import igentuman.nc.block.entity.MultiblockControllerBE;
import igentuman.nc.util.BlockPosInstance;
import igentuman.nc.util.math.MathUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static igentuman.nc.NuclearCraft.debugLog;
import static net.minecraft.world.level.block.Blocks.AIR;

public abstract class AbstractMultiblock implements Multiblock {

    private static final int MAX_PORT_VALIDATION_RETRIES = 3;
    private static final int VALIDATION_RETRY_DELAY = 100;
    private static final TicketType<ChunkPos> VALIDATION_TICKET =
            TicketType.create("nuclearcraft_validation", Comparator.comparingLong(ChunkPos::toLong), 200);
    protected int failedValidations = 0;
    protected volatile boolean toDeleteFlag = false;
    public volatile boolean hasToRefresh = true;
    public BlockPos errorBlockPos = BlockPos.ZERO;
    public int connectedPorts = 0;
    protected int height;
    protected int width;
    protected int depth;
    protected MultiblockController controller;
    public ValidationResult validationResult = ValidationResult.INCOMPLETE;
    public String id;
    public int topCasing = 0;
    public int bottomCasing = 0;
    public int leftCasing = 0;
    public int rightCasing = 0;
    public BlockPos bottomLeft;
    public BlockPos topRight;
    protected boolean outerValid = false;
    protected boolean isFormed = false;
    protected boolean innerValid = false;
    protected final HashSet<Block> validOuterBlocks;
    protected final HashSet<Block> validInnerBlocks;
    protected final HashSet<BlockPos> controllers = new HashSet<>();
    protected final Set<BlockPos> updatedBlocks = Collections.synchronizedSet(new HashSet<>());
    protected final HashMap<Long, BlockEntity> beCache = new HashMap<>();
    protected final HashMap<Long, BlockState> bsCache = new HashMap<>(10000);
    protected final HashMap<Long, ChunkAccess> chunkCache = new HashMap<>();
    private final Set<Long> usedChunks = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean chunkReloaded = new AtomicBoolean();
    protected final HashSet<Long> allBlocks = new HashSet<>(10000);
    protected BlockPosInstance controllerPos;
    protected BlockPosInstance initialPos;
    protected Direction multiblockDirection;
    protected MultiblockControllerBE controllerBe;
    private static final Pattern SPECIAL_BLOCKS = Pattern.compile(".*(fusion_proxy|fusion_core|controller|port|irradiator|rotor|chamber_terminal).*");
    private static final Pattern CONTROLLERS = Pattern.compile(".*(controller|terminal).*");
    private Level level;
    protected AABB structureBounds;
    private CompletableFuture<Void> validationFuture;
    public volatile boolean isValidating = true;
    protected boolean fullValidation = true;
    private final Set<MultiblockPortBE> validationPorts = new HashSet<>();
    private volatile Set<MultiblockPortBE> ports = Set.of();
    private final Set<BlockPos> missingPorts = new LinkedHashSet<>();
    private int portValidationRetries;
    private long validationRetryAt = Long.MIN_VALUE;
    protected AbstractMultiblock(HashSet<Block> validOuterBlocks, HashSet<Block> validInnerBlocks, MultiblockController controller) {
        this.validOuterBlocks = validOuterBlocks;
        this.validInnerBlocks = validInnerBlocks;
        this.controller = controller;
        controllerPos = BlockPosInstance.of(controller().controllerBE().getBlockPos());
        
        debugLog("Created " + getClass().getSimpleName() + " at " + controllerPos.toShortString() + 
                " with " + validOuterBlocks.size() + " valid outer blocks and " + 
                validInnerBlocks.size() + " valid inner blocks");
    }

    public boolean isMarkedForRemoval() {
        return toDeleteFlag;
    }

    public void setForRemoval() {
        toDeleteFlag = true;
    }

    public void dispose() {
        debugLog("Disposing multiblock " + getClass().getSimpleName() + " at " + controllerPos.toShortString());
        
        // Cancel any running validation future to prevent memory leaks
        if (validationFuture != null && !validationFuture.isDone()) {
            validationFuture.cancel(true);
        }
        validationFuture = null;
        
        // Clear caches to prevent memory leaks
        clearCaches();
        
        MultiblockHandler.get(getLevel().dimension()).removeMultiblock(this);
    }

    /**
     * Clears all caches including the new chunk cache
     */
    public void clearCaches() {
        ports = Set.of();
        bsCache.clear();
        beCache.clear();
        chunkCache.clear();
        usedChunks.clear();
        allBlocks.clear();
    }

    /**
     * Clears chunk cache for a specific chunk position
     */
    public void clearChunkCache(int chunkX, int chunkZ) {
        chunkCache.remove(ChunkPos.asLong(chunkX, chunkZ));
    }

    /**
     * Clears chunk cache for the chunk containing the given block position
     */
    public void clearChunkCacheForBlock(BlockPos pos) {
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        clearChunkCache(chunkX, chunkZ);
    }
    
    /**
     * Gets the validation future for this multiblock
     */
    public CompletableFuture<Void> getValidationFuture() {
        return validationFuture;
    }
    
    /**
     * Sets the validation future for this multiblock
     */
    public void setValidationFuture(CompletableFuture<Void> validationFuture) {
        this.validationFuture = validationFuture;
    }
    
    public HashSet<Block> validCornerBlocks() {
        return validOuterBlocks;
    }

    public int height() {
        return height;
    }
    public int width() {
        return width;
    }
    public int depth() {
        return depth;
    }
    public int maxHeight() {
        return 24;
    }
    public int minHeight() {
        return 3;
    }
    public int maxWidth() {
        return 24;
    }
    public int minWidth() {
        return 3;
    }
    public int maxDepth() {
        return 24;
    }
    public int minDepth() {
        return 3;
    }

    public boolean isFormed() {
        return isFormed;
    }

    public boolean isPort(BlockState bs) {
        return bs.hasBlockEntity() && bs.getBlock().asItem().toString().contains("port");
    }

    @Override
    public HashSet<Block> validOuterBlocks() { return validOuterBlocks;  }

    @Override
    public HashSet<Block> validInnerBlocks() { return validInnerBlocks; }

    protected Level getLevel() {
        if(level instanceof ServerLevel) return  level;
        if (controller() == null || controller().controllerBE() == null) {
            return null;
        }
        return controller().controllerBE().getLevel();
    }

    protected void addIfNotExists(BlockPos pos, HashSet<Long> list) {
        list.add(pos.asLong());
    }

    protected void addIfNotExists(long pos, HashSet<Long> list) {
        list.add(pos);
    }

    protected BlockPosInstance initialPos() {
        if (controllerPos == null) {
            controllerPos = BlockPosInstance.copy(controller().controllerBE().getBlockPos());
        }
        if (initialPos == null) {
            initialPos = BlockPosInstance.copy(controllerPos);
        }
        return initialPos.revert();
    }

    public BlockPos getBottomLeftBlock() {
        if (controllerPos != null) {
            controllerPos.revert();
        }
        return new BlockPos(getLeftPos(leftCasing).below(bottomCasing).relative(getControllerDirection(), -depth+1));
    }

    public BlockPos getTopRightBlock() {
        if (controllerPos != null) {
            controllerPos.revert();
        }
        return new BlockPos(getRightPos(rightCasing).above(topCasing));
    }

    public BlockPos getCenterBlock() {
        BlockPos bottomLeft = getBottomLeftBlock();
        BlockPos topRight = getTopRightBlock();
        return new BlockPos(
                (bottomLeft.getX() + topRight.getX()) / 2,
                (bottomLeft.getY() + topRight.getY()) / 2,
                (bottomLeft.getZ() + topRight.getZ()) / 2
        );
    }

    public BlockState getBlockState(long pos) {
        BlockState cached = bsCache.get(pos);
        if (cached != null) {
            return cached;
        }
        
        // Use chunk cache approach instead of getLevel().getBlockState(pos)
        BlockPos blockPos = BlockPos.of(pos);
        BlockState state = getBlockStateFromChunk(blockPos);
        if (state == null) {
            // Fallback to level.getBlockState if chunk approach fails
            state = getLevel().getBlockState(blockPos);
        }
        
        bsCache.put(pos, state);
        return state;
    }

    protected BlockState getBlockState(BlockPosInstance relative, boolean force) {
        BlockState bs = getBlockState(relative);
        if(bs.isAir() && force) {
            // Use chunk cache approach instead of getLevel().getBlockState(relative)
            BlockState state = getBlockStateFromChunk(relative);
            if (state != null) {
                bs = state;
            } else {
                // Fallback to level.getBlockState if chunk approach fails
                bs = getLevel().getBlockState(relative);
            }
        }
        return bs;
    }

    public BlockState getCachedBlockState(BlockPos pos) {
        if (bsCache.containsKey(pos.asLong())) {
            return bsCache.get(pos.asLong());
        }
        return null;
    }

    /**
     * Gets a chunk from cache or loads it if not cached
     */
    protected ChunkAccess getChunkFromCache(int chunkX, int chunkZ) {
        long chunkPos = ChunkPos.asLong(chunkX, chunkZ);
        ChunkAccess chunk = chunkCache.get(chunkPos);
        if (chunk == null) {
            ServerLevel serverLevel = (ServerLevel) getLevel();
            if (serverLevel != null) {
                MinecraftServer server = serverLevel.getServer();
                ServerChunkCache chunkSource = serverLevel.getChunkSource();
                ChunkPos pos = new ChunkPos(chunkX, chunkZ);
                Supplier<ChunkAccess> loadChunk = () -> {
                    chunkSource.addRegionTicket(VALIDATION_TICKET, pos, 0, pos);
                    ChunkAccess loaded = chunkSource.getChunk(chunkX, chunkZ, true);
                    if (loaded != null) {
                        usedChunks.add(chunkPos);
                    }
                    return loaded;
                };
                chunk = server.isSameThread() ? loadChunk.get() : server.submit(loadChunk).join();
                if (chunk != null) {
                    chunkCache.put(chunkPos, chunk);
                }
            }
        }
        return chunk;
    }

    protected BlockState getBlockStateFromChunk(BlockPos pos) {
        ServerLevel serverLevel = (ServerLevel) getLevel();
        if (serverLevel == null) {
            return null;
        }

        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        ChunkAccess chunk = getChunkFromCache(chunkX, chunkZ);
        
        if (chunk == null) {
            return null;
        }

        int sectionIndex = serverLevel.getSectionIndex(pos.getY());
        if (sectionIndex < 0 || sectionIndex >= chunk.getSections().length) {
            return null;
        }
        
        LevelChunkSection section = chunk.getSections()[sectionIndex];
        if (section == null || section.hasOnlyAir()) {
            return AIR.defaultBlockState();
        }

        int localX = pos.getX() & 15;
        int localY = pos.getY() & 15;
        int localZ = pos.getZ() & 15;
        
        return section.getBlockState(localX, localY, localZ);
    }

    protected BlockEntity getBlockEntityFromChunk(BlockPos pos) {
        ServerLevel serverLevel = (ServerLevel) getLevel();
        if (serverLevel == null) {
            return null;
        }

        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        ChunkAccess chunk = getChunkFromCache(chunkX, chunkZ);
        
        if (chunk == null) {
            return null;
        }

        return chunk.getBlockEntity(pos);
    }

    public BlockState getBlockState(BlockPos pos) {
        final long packedPos = pos.asLong();
        if (bsCache.containsKey(packedPos)) {
            return bsCache.get(packedPos);
        }
        
        // Use chunk cache approach instead of getLevel().getBlockState(pos)
        BlockState state = getBlockStateFromChunk(pos);
        if (state == null) {
            // Fallback to level.getBlockState if chunk approach fails
            state = getLevel().getBlockState(pos);
        }
        
        bsCache.put(packedPos, state);
        return state;
    }

    public boolean isValidForOuter(BlockPos pos)
    {
        if (getLevel() == null) {
            debugLog("Level is null when checking outer block at " + pos.toShortString());
            return false;
        }
        try {
            Block block = getBlockState(pos).getBlock();
            return validOuterBlocks().contains(block);
        } catch (NullPointerException e) { 
            debugLog("NullPointerException when checking outer block at " + pos.toShortString() + ": " + e.getMessage());
        }
        return false;
    }

    public boolean isValidCorner(BlockPos pos)
    {
        try {
            return  validCornerBlocks().contains(getBlockState(pos).getBlock());
        } catch (NullPointerException ignored) { }
        return false;
    }

    public boolean isValidForInner(BlockState bs)
    {
        return bs.isAir() || validInnerBlocks().contains(bs.getBlock());
    }

    public boolean isValidForInner(BlockPos pos)
    {
        if (getLevel() == null) {
            debugLog("Level is null when checking inner block at " + pos.toShortString());
            return false;
        }
        return isValidForInner(getBlockState(pos));
    }

    public void cacheBlockStates(AABB excludeArea) {
        if(!fullValidation) {
            return;
        }

        long startTime = System.currentTimeMillis();
        int minX = bottomLeft.getX();
        int minY = bottomLeft.getY();
        int minZ = bottomLeft.getZ();
        int maxX = topRight.getX();
        int maxY = topRight.getY();
        int maxZ = topRight.getZ();
        
        debugLog("Caching block states for area: " + minX + "," + minY + "," + minZ + " to " + maxX + "," + maxY + "," + maxZ);
        
        ServerLevel serverLevel = (ServerLevel) getLevel();
        ChunkAccess currentChunk = null;
        int lastChunkX = Integer.MIN_VALUE;
        int lastChunkZ = Integer.MIN_VALUE;
        int cachedBlocks = 0;
        int chunksProcessed = 0;

        for (int x = minX; x <= maxX; x++) {
            int chunkX = x >> 4;
            for (int z = minZ; z <= maxZ; z++) {
                int chunkZ = z >> 4;
                if (chunkX != lastChunkX || chunkZ != lastChunkZ) {
                    currentChunk = getChunkFromCache(chunkX, chunkZ);
                    lastChunkX = chunkX;
                    lastChunkZ = chunkZ;
                    chunksProcessed++;
                }
                if (currentChunk == null) continue;

                for (int y = minY; y <= maxY; y++) {
                    int sectionIndex = serverLevel.getSectionIndex(y);
                    LevelChunkSection section = currentChunk.getSections()[sectionIndex];
                    if (section == null || section.hasOnlyAir()) continue;

                    int localX = x & 15;
                    int localY = y & 15;
                    int localZ = z & 15;
                    if(excludeArea != null && excludeArea.contains(new Vec3(x,y,z))) {
                        continue;
                    }
                    BlockState state = section.getBlockState(localX, localY, localZ);

                    bsCache.put(BlockPos.asLong(x, y, z), state);
                    cachedBlocks++;
                }
            }
        }
        
        long elapsedTime = System.currentTimeMillis() - startTime;
        debugLog("Cached " + cachedBlocks + " block states from " + chunksProcessed + " chunks in " + elapsedTime + "ms");
    }

    public int resolveHeight()
    {
        debugLog("Resolving height from position " + initialPos().toShortString());
        
        for (int i = 1; i <= maxHeight()+2; i++) {
            if (!isValidForOuter(initialPos().above(i))) {
                topCasing = i - 1;
                height = i;
                debugLog("Found top boundary at offset " + i + ", topCasing=" + topCasing);
                break;
            }
        }
        for (int i = 1; i <= maxHeight()+2; i++) {
            if (!isValidForOuter(initialPos().below(i))) {
                bottomCasing = i - 1;
                height += i - 1;
                debugLog("Found bottom boundary at offset " + i + ", bottomCasing=" + bottomCasing);
                break;
            }
        }

        debugLog("Resolved height: " + height + " (top=" + topCasing + ", bottom=" + bottomCasing + ")");
        return height;
    }

    public int resolveWidth()
    {
        debugLog("Resolving width from position " + initialPos().toShortString());
        
        for(int i = 1; i <= maxWidth()+2; i++) {
            if (!isValidForOuter(getLeftPos(i).above(topCasing))) {
                leftCasing = i-1;
                width = i;
                debugLog("Found left boundary at offset " + i + ", leftCasing=" + leftCasing);
                break;
            }
        }
        for(int i = 1; i <= maxWidth()+2; i++) {
            if (!isValidForOuter(getRightPos(i).above(topCasing))) {
                rightCasing = i-1;
                width += i-1;
                debugLog("Found right boundary at offset " + i + ", rightCasing=" + rightCasing);
                break;
            }
        }
        
        debugLog("Resolved width: " + width + " (left=" + leftCasing + ", right=" + rightCasing + ")");
        return width;
    }

    public int resolveDepth()
    {
        debugLog("Resolving depth from position " + initialPos().toShortString());
        
        for(int i = 1; i <= maxDepth()+2; i++) {
            if (!isValidForOuter(getForwardPos(i).below(bottomCasing))) {
                depth = i;
                debugLog("Found depth boundary at offset " + i);
                break;
            }
        }
        
        debugLog("Resolved depth: " + depth);
        return depth;
    }

    protected Block getBlock(BlockPos pos) {
        if(getLevel() == null) {
            return AIR;
        }
        return getBlockState(pos).getBlock();
    }

    protected MultiblockControllerBE controllerBE() {
        if (controllerBe == null) {
            controllerBe = controller().controllerBE();
        }
        return controllerBe;
    }

    public void resolveDimensions()
    {
        if (getMultiblockDirection() == null)  return;
        resolveHeight();
        resolveDepth();
        resolveWidth();
        topRight = getTopRightBlock();
        bottomLeft = getBottomLeftBlock();
        controllerBE().topRight = new BlockPos(topRight);
        controllerBE().bottomLeft = new BlockPos(bottomLeft);
    }

    public void updateAABB()
    {
        if(bottomLeft == null || topRight == null) {
            findCorners();
        }
        structureBounds = new AABB(bottomLeft, topRight);
    }

    @Override
    public void validateOuter() {
        outerValid = false;
        debugLog("Starting outer validation for multiblock at " + controllerPos.toShortString() + " (Type: " + getClass().getSimpleName() + ")");
        
        resolveDimensions();
        debugLog("Resolved dimensions: " + width + "x" + height + "x" + depth + " (WxHxD)");

        if (width > maxWidth() || height > maxHeight() || depth > maxDepth())
        {
            validationResult = ValidationResult.TOO_BIG;
            debugLog("Validation failed - TOO_BIG: " + width + "x" + height + "x" + depth + " exceeds max " + maxWidth() + "x" + maxHeight() + "x" + maxDepth());
            return;
        }

        if (width < minWidth() || height < minHeight() || depth < minDepth())
        {
            validationResult = ValidationResult.TOO_SMALL;
            debugLog("Validation failed - TOO_SMALL: " + width + "x" + height + "x" + depth + " below min " + minWidth() + "x" + minHeight() + "x" + minDepth());
            return;
        }

        findCorners();

        cacheBlockStates(null);
        debugLog("Cached block states for validation area. Corners: " + bottomLeft.toShortString() + " to " + topRight.toShortString() +
                ", Total cached: " + bsCache.size());
        
        int totalOuterBlocks = 0;
        int validOuterBlocks = 0;
        int cornerBlocks = 0;
        int validCornerBlocks = 0;
        Direction controllerDirection = getControllerDirection();
        for(int y = 0; y < height; y++) {
            for(int x = 0; x < width; x++) {
                for (int z = 0; z < depth; z++) {
                    if (y == 0 || x == 0 || z == 0 || y == height-1 || x == width-1 || z == depth-1) {
                        BlockPos currentPos = getSidePos(x - leftCasing).above(y - bottomCasing).relative(controllerDirection, -z);
                        totalOuterBlocks++;
                        
                        if (((y == 0 || y == height-1) && (z == 0 || z == depth - 1))
                        || ((y == 0 || y == height-1) && (x == 0 || x == width - 1))
                        || ((z == 0 || z == depth-1) && (x == 0 || x == width - 1))
                        ) {
                            cornerBlocks++;
                            if (!isValidCorner(currentPos)) {
                                validationResult = ValidationResult.WRONG_CORNER;
                                errorBlockPos = new BlockPos(currentPos);
                                debugLog("Validation failed - WRONG_CORNER at " + currentPos.toShortString() + 
                                        " - Expected corner block, found: " + getBlockState(currentPos).getBlock().getDescriptionId());
                                return;
                            }
                            validCornerBlocks++;
                        } else if (!isValidForOuter(currentPos)) {
                            validationResult = ValidationResult.WRONG_OUTER;
                            errorBlockPos = new BlockPos(currentPos);
                            debugLog("Validation failed - WRONG_OUTER at " + currentPos.toShortString() + 
                                    " - Expected outer block, found: " + getBlockState(currentPos).getBlock().getDescriptionId());
                            return;
                        } else {
                            validOuterBlocks++;
                        }
                        processOuterBlock(currentPos);
                    }
                }
            }
        }
        
        debugLog("Outer block validation complete - Total: " + totalOuterBlocks + 
                ", Valid outer: " + validOuterBlocks + ", Corner blocks: " + cornerBlocks + 
                ", Valid corners: " + validCornerBlocks);
        
        if (controllers.size() > 1) {
            validationResult = ValidationResult.TOO_MANY_CONTROLLERS;
            debugLog("Validation failed - TOO_MANY_CONTROLLERS: Found " + controllers.size() + " controllers");
            return;
        }
        
        debugLog("Found " + connectedPorts + " connected ports");
        outerValid = true;
        validationResult = ValidationResult.VALID;
        debugLog("Outer validation completed successfully");
        updateAABB();
    }

    protected void findCorners() {
        BlockPos leftFront = new BlockPosInstance(getLeftPos(leftCasing));
        BlockPos leftBack = new BlockPosInstance(getLeftPos(leftCasing).relative(getControllerDirection(), -depth+1));
        BlockPos rightFront = new BlockPosInstance(getRightPos(rightCasing));
        BlockPos rightBack = new BlockPosInstance(getRightPos(rightCasing).relative(getControllerDirection(), -depth+1));
        int minX = MathUtils.min(leftFront.getX(), rightFront.getX(), leftBack.getX(), rightBack.getX());
        int minZ = MathUtils.min(leftFront.getZ(), rightFront.getZ(), leftBack.getZ(), rightBack.getZ());
        int maxX = MathUtils.max(leftFront.getX(), rightFront.getX(), leftBack.getX(), rightBack.getX());
        int maxZ = MathUtils.max(leftFront.getZ(), rightFront.getZ(), leftBack.getZ(), rightBack.getZ());
        bottomLeft = new BlockPosInstance(minX, leftFront.getY() - bottomCasing, minZ);
        topRight = new BlockPosInstance(maxX, leftFront.getY() + topCasing, maxZ);
        debugLog("Calculated bounds: bottomLeft=" + bottomLeft.toShortString() + ", topRight=" + topRight.toShortString());
    }

    protected void processOuterBlock(BlockPos pos) {
        BlockState state = getBlockState(pos);
        addIfNotExists(pos, allBlocks);
        if (CONTROLLERS.matcher(state.getBlock().asItem().toString()).matches()) {
            controllers.add(pos);
        }
        if (!isPort(state)) {
            attachMultiblock(pos);
        } else if (getBlockEntity(pos, true) instanceof MultiblockPortBE port && !port.isRemoved()) {
            attachMultiblock(port);
            validationPorts.add(port);
            connectedPorts = validationPorts.size();
        } else {
            beCache.remove(pos.asLong());
            bsCache.remove(pos.asLong());
            missingPorts.add(new BlockPos(pos));
        }
    }

    protected void beginPortValidation() {
        ports = Set.of();
        validationPorts.clear();
        missingPorts.clear();
        connectedPorts = 0;
        chunkCache.clear();
    }

    protected boolean validatePorts() {
        if (missingPorts.isEmpty()) return true;
        errorBlockPos = missingPorts.iterator().next();
        validationResult = ValidationResult.INCOMPLETE;
        outerValid = false;
        if (portValidationRetries < MAX_PORT_VALIDATION_RETRIES) {
            portValidationRetries++;
            hasToRefresh = true;
        }
        return false;
    }

    protected void finishValidation() {
        if (missingPorts.isEmpty()) {
            portValidationRetries = 0;
        }
        boolean formed = outerValid && innerValid;
        ports = formed ? Set.copyOf(validationPorts) : Set.of();
        isFormed = formed;
    }

    public void validateInner() {
        validateInner(false);
    }

    public void validateInner(boolean force) {
        innerValid = false;
        debugLog("Starting inner validation for multiblock at " + controllerPos.toShortString());
        
        int totalInnerBlocks = 0;
        int validInnerBlocks = 0;
        int airBlocks = 0;
        
        int innerHeight = resolveHeight();
        int innerWidth = resolveWidth();
        int innerDepth = resolveDepth();
        for(int y = 1; y < innerHeight-1; y++) {
            for(int x = 1; x < innerWidth-1; x++) {
                for (int z = 1; z < innerDepth-1; z++) {
                    BlockPosInstance toCheck = new BlockPosInstance(getSidePos(x - leftCasing).above(y - bottomCasing).relative(getControllerDirection(), -z));
                    totalInnerBlocks++;
                    
                    if (!isValidForInner(toCheck)) {
                        validationResult = ValidationResult.WRONG_INNER;
                        errorBlockPos = new BlockPos(toCheck);
                        debugLog("Validation failed - WRONG_INNER at " + toCheck.toShortString() + 
                                " - Invalid inner block: " + getBlockState(toCheck).getBlock().getDescriptionId());
                        return;
                    }
                    
                    if (getBlockState(toCheck).isAir()) {
                        airBlocks++;
                    } else {
                        validInnerBlocks++;
                    }
                    
                    processInnerBlock(toCheck.copy());
                }
            }
        }
        
        debugLog("Inner validation complete - Total: " + totalInnerBlocks + 
                ", Valid inner blocks: " + validInnerBlocks + ", Air blocks: " + airBlocks);
        
        innerValid = true;
        validationResult = ValidationResult.VALID;
        debugLog("Inner validation completed successfully");
    }

    protected boolean processInnerBlock(BlockPos toCheck) {
        addIfNotExists(toCheck, allBlocks);
        attachMultiblock(toCheck);
        return true;
    }

    protected void attachMultiblock(BlockPos pos) {
        attachMultiblock(getBlockEntity(pos));
    }

    protected BlockEntity getBlockEntity(BlockPos pos, boolean...forceFlag) {
        boolean force = forceFlag.length > 0 && forceFlag[0];
        final long packedPos = pos.asLong();
        
        if (beCache.containsKey(packedPos)) {
            if(force) {
                // Use chunk cache approach instead of getLevel().getExistingBlockEntity(pos)
                BlockEntity be = getBlockEntityFromChunk(pos);
                if(be != null) {
                    beCache.put(packedPos, be);
                } else {
                    return null;
                }
            }
            return beCache.get(packedPos);
        }
        
        // Use chunk cache approach instead of getLevel().getExistingBlockEntity(pos)
        BlockEntity be = getBlockEntityFromChunk(pos);
        if(be != null) {
            beCache.put(packedPos, be);
        }
        return be;
    }

    protected void attachMultiblock(BlockEntity be) {
        if (be instanceof MultiblockAttachable part) {
            part.setMultiblock(this);
        }
    }

    public boolean isLoaded(BlockPos pos)
    {
        return getLevel().isLoaded(pos);
    }

    public void onControllerRemoved() {
        for(long packedPos: allBlocks) {
            if (!isLoaded(BlockPos.of(packedPos))) continue;
            BlockEntity be = getBlockEntity(packedPos);
            if (be instanceof MultiblockAttachable<?,?> multiblockAttachable) {
                multiblockAttachable.setMultiblock(null);
            }
        }
        dispose();
    }

    private BlockEntity getBlockEntity(long packedPos) {
        if (beCache.containsKey(packedPos)) {
            return beCache.get(packedPos);
        }
        BlockEntity be = getLevel().getBlockEntity(BlockPos.of(packedPos));
        beCache.put(packedPos, be);
        return be;
    }

    public BlockPos getForwardPos(int i) {
        return initialPos().relative(getControllerDirection(), -i);
    }

    public BlockPos getLeftPos(int i)
    {
        return getSidePos(-i);
    }

    public BlockPos getRightPos(int i)
    {
        return getSidePos(i);
    }

    public BlockPos getSidePos(int i) {
        return switch (getMultiblockDirection().ordinal()) {
            case 3 -> initialPos().east(i);
            case 5 -> initialPos().north(i);
            case 2 -> initialPos().west(i);
            case 4 -> initialPos().south(i);
            default -> null;
        };
    }

    protected abstract Direction getControllerDirection();

    protected Direction getMultiblockDirection() {
        if(multiblockDirection == null) {
            multiblockDirection = getControllerDirection();
        }
        return multiblockDirection;
    }

    @Override
    public void validate() {
        isValidating = true;
        try {
            beginPortValidation();
            validateStructure();
        } finally {
            isValidating = false;
        }
    }

    private void validateStructure() {
        failedValidations++;
        if(failedValidations > 10) {
            toDeleteFlag = true;
            return;
        }
        long startTime = System.currentTimeMillis();
        debugLog("=== Starting full validation for " + getClass().getSimpleName() + " at " + initialPos().toShortString() + " ===");
        
        topRight = null;
        bottomLeft = null;
        validationResult = ValidationResult.INCOMPLETE;
        controllers.clear();
        
        debugLog("Cleared validation caches and reset state");

        validateOuter();
        if (isOuterValid() && !validatePorts()) {
            failedValidations--;
        }
        if (isOuterValid()) {
            debugLog("Outer validation passed, proceeding to inner validation");
            validateInner();
        } else{
            debugLog("Outer validation failed with result: " + validationResult + 
                    (errorBlockPos != null ? " at " + errorBlockPos.toShortString() : ""));
            innerValid = false;
            clearStats();
        }
        
        innerValid = validationResult.isValid;
        finishValidation();
        
        if (isFormed) {
            failedValidations--;
            validationResult = ValidationResult.VALID;
            fullValidation = false;
            debugLog("Multiblock formation successful!");
        } else {
            controller.clearStats();
            debugLog("Multiblock formation failed - Outer valid: " + outerValid + ", Inner valid: " + innerValid);
        }

        long elapsedTime = System.currentTimeMillis() - startTime;
        controllerBE().validationTime = elapsedTime;
        controllerBE().validationsCounter++;
        debugLog("=== Validation completed for " + getClass().getSimpleName() + " at " + initialPos().toShortString() +
                " in " + elapsedTime + "ms - Result: " + validationResult + " ===");
    }

    public boolean isInnerValid() {
        return innerValid;
    }

    public boolean isOuterValid() {
        return outerValid;
    }

    public MultiblockController controller() {
        return controller;
    }

    public void onNeighborChange(BlockState state, BlockPos pos, BlockPos neighbor) {
        //we only update if something changes within the multiblock
        if (shouldRefreshCache(state, pos, neighbor)) {
            hasToRefresh = true;
        }
    }

    private boolean shouldRefreshCache(BlockState state, BlockPos pos, BlockPos neighbor) {
        if (bottomLeft != null && topRight != null) {
            if (neighbor.getX() < bottomLeft.getX() || neighbor.getY() < bottomLeft.getY() || neighbor.getZ() < bottomLeft.getZ() ||
                    neighbor.getX() > topRight.getX() || neighbor.getY() > topRight.getY() || neighbor.getZ() > topRight.getZ()) {
                return false;
            }
        }
        if(!allBlocks.contains(neighbor.asLong())) {
            return false;
        }
        BlockEntity neighborBe = getBlockEntity(neighbor);
        if (neighborBe instanceof MultiblockAttachable<?,?> part) {
            return part.canInvalidateCache();
        }
        return true;
    }
    protected boolean canTick = true;

    public void tick(Level level) {
        if(controllerBE() != null) {
            controllerBE().multiblockTicksCounter++;
        }
        refreshAfterChunkReload();
        processBlockChanges();
        if (!shouldValidate(level)) return;
        this.level = level;
        canTick = false;
        
        debugLog("Tick triggered validation for " + getClass().getSimpleName() + " at " + controllerPos.toShortString());
        
        validationResult = ValidationResult.INCOMPLETE;
        innerValid = false;
        outerValid = false;
        isFormed = false;
        hasToRefresh = false;
        try {
            validateWithRetry(level);
        } finally {
            canTick = true;
        }
    }

    void onChunkLoaded(long chunkPos) {
        if (usedChunks.contains(chunkPos)) {
            chunkReloaded.set(true);
        }
    }

    protected void refreshAfterChunkReload() {
        if (chunkReloaded.getAndSet(false)) {
            beCache.clear();
            chunkCache.clear();
            hasToRefresh = true;
        }
    }

    protected boolean shouldValidate(Level level) {
        return canTick && hasToRefresh && level.getGameTime() >= validationRetryAt;
    }

    protected void validateWithRetry(Level level) {
        int previousFailures = failedValidations;
        try {
            validate();
            validationRetryAt = Long.MIN_VALUE;
        } catch (RuntimeException exception) {
            failedValidations = previousFailures;
            if (validationRetryAt == Long.MIN_VALUE) {
                validationRetryAt = level.getGameTime() + VALIDATION_RETRY_DELAY;
                hasToRefresh = true;
            }
            throw exception;
        }
    }

    protected void processBlockChanges() {
        Set<BlockPos> changedBlocks;
        synchronized (updatedBlocks) {
            if (updatedBlocks.isEmpty()) return;
            changedBlocks = new HashSet<>(updatedBlocks);
            updatedBlocks.clear();
        }
        for (BlockPos pos : changedBlocks) {
            if (!hasToRefresh && missingPorts.contains(pos)) {
                clearChunkCacheForBlock(pos);
                BlockState state = getBlockStateFromChunk(pos);
                BlockEntity entity = getBlockEntityFromChunk(pos);
                if ((state != null && !isPort(state))
                        || (entity instanceof MultiblockPortBE port && !port.isRemoved())) {
                    hasToRefresh = true;
                }
            }
            removeFromCacheIfChanged(pos);
        }
    }

    public void removeFromCacheIfChanged(BlockPos pos) {
        if (beCache.containsKey(pos.asLong())) {
            BlockEntity be = getLevel().getBlockEntity(pos);
            if(be != beCache.get(pos.asLong())) {
                beCache.remove(pos.asLong());
                hasToRefresh = true;
            }
        }
        if (bsCache.containsKey(pos.asLong())) {
            // Use chunk cache approach instead of getLevel().getBlockState(pos)
            BlockState bs = getBlockStateFromChunk(pos);
            if (bs == null) {
                // Fallback to level.getBlockState if chunk approach fails
                bs = getLevel().getBlockState(pos);
            }
            BlockState cachedBs = bsCache.get(pos.asLong());
            if(cachedBs == null || !bs.is(cachedBs.getBlock())) {
                bsCache.remove(pos.asLong());
                // Also clear chunk cache for this chunk since block changed
                int chunkX = pos.getX() >> 4;
                int chunkZ = pos.getZ() >> 4;
                chunkCache.remove(ChunkPos.asLong(chunkX, chunkZ));
                hasToRefresh = true;
            }
        }
    }

    public void onBlockDestroyed(BlockState state, Level level, BlockPos pos, Explosion explosion) {
        updatedBlocks.add(new BlockPos(pos));
    }

    public void onBlockChange(BlockPos pos) {
        updatedBlocks.add(new BlockPos(pos));
    }

    public String getId() {
        return id;
    }

    public boolean checkAttachmentToBlock(Class<?> toCheck, Level level, BlockPos pos, Direction dir) {
        return false;
    }

    public boolean isLoaded() {
        if (controllerPos == null) return false;
        if (getLevel() == null) return false;
        return getLevel().getChunkSource().hasChunk(controllerPos.getX() >> 4, controllerPos.getZ() >> 4);
    }

    public ChunkPos getChunk() {
        return new ChunkPos(controllerPos.getX() >> 4, controllerPos.getZ() >> 4);
    }

    public boolean containsPos(BlockPos pos) {
        return allBlocks.contains(pos.asLong()) || inAABB(pos);
    }

    private boolean inAABB(BlockPos pos) {
        if(structureBounds == null) return false;
        return structureBounds.contains(pos.getCenter());
    }

    public void wipeCache() {
        if(isValidating) return;
        fullValidation = true;
        portValidationRetries = 0;
        validationRetryAt = Long.MIN_VALUE;
        ports = Set.of();
        beCache.clear();
        chunkCache.clear();
        usedChunks.clear();
        bsCache.clear();
        allBlocks.clear();
        controllers.clear();
        bottomLeft = null;
        topRight = null;
        errorBlockPos = BlockPos.ZERO;
        validationResult = ValidationResult.INCOMPLETE;
        isFormed = false;
        innerValid = false;
        outerValid = false;
        height = 0;
        width = 0;
        depth = 0;
        hasToRefresh = true;
    }

    public boolean isValidating() {
        return isValidating;
    }

    public Set<MultiblockPortBE> getPorts() {
        return ports;
    }
}
