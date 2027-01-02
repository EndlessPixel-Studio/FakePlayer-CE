/*
 * Modified by yigemingzii, August 2026
 * - Opened the fake player inventory GUI from root and gui commands
 */
package io.github.hello09x.fakeplayer.core.command;

import static io.github.hello09x.devtools.command.Commands.*;
import static io.github.hello09x.fakeplayer.core.command.CommandSupports.*;
import static net.kyori.adventure.text.Component.translatable;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.CommandPermission;
import dev.jorel.commandapi.arguments.ArgumentSuggestions;
import dev.jorel.commandapi.arguments.EntitySelectorArgument;
import dev.jorel.commandapi.arguments.GreedyStringArgument;
import dev.jorel.commandapi.arguments.MultiLiteralArgument;
import dev.jorel.commandapi.arguments.StringArgument;
import io.github.endlesspixel.fakeplayer.core.command.impl.SpawnJsonCommand;
import io.github.endlesspixel.fakeplayer.core.manager.AutoScheduleManager;
import io.github.hello09x.devtools.core.translation.TranslatorUtils;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.command.impl.*;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.constant.Direction;
import io.github.hello09x.fakeplayer.core.gui.FakeplayerGui;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.repository.model.Feature;
import java.util.List;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

@Singleton
public class CommandRegistry {

  @Inject private ActionCommand actionCommand;
  @Inject private CmdCommand cmdCommand;
  @Inject private ConfigCommand configCommand;
  @Inject private DistanceCommand distanceCommand;
  @Inject private ExpmeCommand expmeCommand;
  @Inject private GotoCommand gotoCommand;
  @Inject private FakeplayerGui fakeplayerGui;
  @Inject private HoldCommand holdCommand;
  @Inject private InvseeCommand invseeCommand;

  @Inject private EnderchestCommand enderchestCommand;
  @Inject private KickCommand kickCommand;
  @Inject private KickallCommand kickallCommand;
  @Inject private KillCommand killCommand;
  @Inject private KillallCommand killallCommand;
  @Inject private ListCommand listCommand;
  @Inject private MoveCommand moveCommand;
  @Inject private ReloadCommand reloadCommand;
  @Inject private RenameCommand renameCommand;
  @Inject private MigrateCommand migrateCommand;
  @Inject private RespawnCommand respawnCommand;
  @Inject private UpdateCommand updateCommand;
  @Inject private VersionCommand versionCommand;
  @Inject private SysInfoCommand sysInfoCommand;
  @Inject private LangCommand langCommand;
  @Inject private RideCommand rideCommand;
  @Inject private RotationCommand rotationCommand;
  @Inject private SelectCommand selectCommand;
  @Inject private SetCommand setCommand;
  @Inject private SetPingCommand setPingCommand;
  @Inject private SkinCommand skinCommand;
  @Inject private SleepCommand sleepCommand;
  @Inject private SneakCommand sneakCommand;
  @Inject private SprintCommand sprintCommand;
  @Inject private SpawnCommand spawnCommand;
  @Inject private SpawnJsonCommand spawnJsonCommand;
  @Inject private StatusCommand statusCommand;
  @Inject private SwapCommand swapCommand;
  @Inject private TeleportCommand teleportCommand;
  @Inject private TickCommand tickCommand;
  @Inject private DebugCommand debugCommand;
  @Inject private StopCommand stopCommand;

  @Inject private SayCommand sayCommand;
  @Inject private AiChatCommand aiChatCommand;

  @Inject private PasswordCommand passwordCommand;

  @Inject private FollowCommand followCommand;

  @Inject private PacketCommand packetCommand;

  @Inject private ChangepasswordCommand changepasswordCommand;

  @Inject private ScriptCommand scriptCommand;

  @Inject private ScheduleCommand scheduleCommand;

  @Inject private AuditCommand auditCommand;

  @Inject private FakeplayerConfig config;
  @Inject private AllTargetExpansion allTargetExpansion;

  public void register() {
    var helpLocale = TranslatorUtils.getDefaultLocale(Main.getInstance());
    var helpLocalizer = new CommandHelpLocalizer(Main.getInstance(), helpLocale);
    var root =
        command("fakeplayer")
            .withAliases("fp", "fakeplayerce", "fpce")
            .withUsage("type fp ? for more information", "hello09x [汤姆]")
            .withPermission(Permission.spawn)
            .withSubcommands(
                command("gui")
                    .withPermission(Permission.gui)
                    .withShortDescription("fakeplayer.command.gui.description")
                    .executesPlayer(fakeplayerGui::openCommand),
                command("select")
                    .withPermission(Permission.select)
                    .withShortDescription("fakeplayer.command.select.description")
                    .withRequirement(CommandSupports::needSelect)
                    .withOptionalArguments(fakeplayer("name"))
                    .executesPlayer(selectCommand::select),
                command("selection")
                    .withPermission(Permission.selection)
                    .withShortDescription("fakeplayer.command.selection.description")
                    .withRequirement(CommandSupports::needSelect)
                    .executesPlayer(selectCommand::selection),
                command("spawn")
                    .withPermission(Permission.spawn)
                    .withShortDescription("fakeplayer.command.spawn.description")
                    .withOptionalArguments(
                        text("name"),
                        bukkitWorld("world"),
                        location("location"),
                        new GreedyStringArgument("nbt").withPermission(Permission.spawnNbt))
                    .executes(spawnCommand::spawn),
                command("spawnjson")
                    .withPermission(Permission.spawnJson)
                    .withShortDescription("fakeplayer.command.spawn.json.description")
                    .withArguments(new GreedyStringArgument("json"))
                    .executes(spawnJsonCommand::spawn),
                command("packet")
                    .withPermission(Permission.packet)
                    .withShortDescription("fakeplayer.command.packet.description")
                    .withSubcommands(
                        command("spawn")
                            .withPermission(Permission.packetSpawn)
                            .withShortDescription("fakeplayer.command.packet.spawn.description")
                            .withArguments(text("name"))
                            .executes(packetCommand.spawn()),
                        command("list")
                            .withPermission(Permission.packetList)
                            .withShortDescription("fakeplayer.command.packet.list.description")
                            .executes(packetCommand.list()),
                        command("kick")
                            .withPermission(Permission.packetKick)
                            .withShortDescription("fakeplayer.command.packet.kick.description")
                            .withArguments(text("name"))
                            .executes(packetCommand.kick()),
                        command("say")
                            .withPermission(Permission.packetSay)
                            .withShortDescription("fakeplayer.command.packet.say.description")
                            .withArguments(text("name"), new GreedyStringArgument("message"))
                            .executes(packetCommand.say())),
                command("spawnuuid")
                    .withPermission(Permission.spawnUUID)
                    .withShortDescription("fakeplayer.command.spawnuuid.deprecated")
                    .withArguments(text("name").withPermission(Permission.spawnName), text("uuid"))
                    .withOptionalArguments(
                        bukkitWorld("world").withPermission(Permission.spawnLocation),
                        location("location").withPermission(Permission.spawnLocation))
                    .executes(spawnCommand::spawnWithUuid),
                command("rename")
                    .withPermission(Permission.rename)
                    .withShortDescription("fakeplayer.command.rename.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withArguments(fakeplayerName("name"), text("new-name"))
                    // 名称被占用时, 追加 force 才能接管。
                    // 注意 MultiLiteralArgument 的第一个参数是节点名, 后面才是可选值,
                    // 只传一个会被当成「没有字面量」并在 CommandAPI 12.1.0+ 直接抛异常
                    .withOptionalArguments(new MultiLiteralArgument("force", "force"))
                    .executes(renameCommand::rename),
                command("kick")
                    .withPermission(Permission.kick)
                    .withShortDescription("fakeplayer.command.kick.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayers("names"))
                    .executes(kickCommand::kick),
                command("kill")
                    .withPermission(Permission.kill)
                    .withShortDescription("fakeplayer.command.kill.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayers("names"))
                    .executes(killCommand::kill),
                command("list")
                    .withPermission(Permission.list)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withShortDescription("fakeplayer.command.list.description")
                    .withOptionalArguments(int32("page", 1), int32("size", 1))
                    .executes(listCommand::list),
                command("distance")
                    .withPermission(Permission.distance)
                    .withShortDescription("fakeplayer.command.distance.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executesPlayer(distanceCommand::distance),
                command("skin")
                    .withPermission(Permission.skin)
                    .withShortDescription("fakeplayer.command.skin.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withArguments(offlinePlayer("player"))
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(skinCommand::skin),
                command("invsee")
                    .withShortDescription("fakeplayer.command.invsee.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executesPlayer(invseeCommand::invsee),
                command("enderchest")
                    .withAliases("ec")
                    .withShortDescription("fakeplayer.command.enderchest.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executesPlayer(enderchestCommand::enderchest),
                command("hold")
                    .withPermission(Permission.hold)
                    .withShortDescription("fakeplayer.command.hold.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withArguments(int32("slot", 1, 9))
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(holdCommand::hold),
                command("status")
                    .withPermission(Permission.status)
                    .withShortDescription("fakeplayer.command.status.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(statusCommand::status),
                command("respawn")
                    .withRequirement(CommandSupports::hasFakeplayerForRespawn)
                    .withShortDescription("fakeplayer.command.respawn.description")
                    .withPermission(Permission.respawn)
                    .withOptionalArguments(fakeplayer("name", Entity::isDead))
                    .executes(respawnCommand::respawn),
                command("set")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withShortDescription("fakeplayer.command.set.description")
                    .withPermission(Permission.set)
                    .withArguments(
                        configKey("feature", Feature::hasModifier),
                        configValue("feature", "option"))
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(setCommand::set),
                command("setping")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withShortDescription("fakeplayer.command.setping.description")
                    .withPermission(Permission.setping)
                    .withArguments(int32("ping", 0, Integer.MAX_VALUE))
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(setPingCommand::setPing),
                command("config")
                    .withPermission(Permission.config)
                    .withShortDescription("fakeplayer.command.config.description")
                    .withSubcommands(
                        command("set")
                            .withArguments(configKey("feature"), configValue("feature", "option"))
                            .withOptionalArguments(offlinePlayer("player"))
                            .executes(configCommand::setConfig),
                        command("list")
                            .withOptionalArguments(offlinePlayer("player"))
                            .executes(configCommand::listConfig),
                        command("help")
                            .withShortDescription("fakeplayer.command.config.help")
                            .executes(
                                (sender, args) -> {
                                  sender.sendMessage(
                                      translatable("fakeplayer.command.config.help"));
                                }))
                    .executes(configCommand::listConfig),
                command("expme")
                    .withPermission(Permission.expme)
                    .withShortDescription("fakeplayer.command.expme.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executesPlayer(expmeCommand::expme),
                command("goto")
                    .withPermission(Permission.goto_)
                    .withShortDescription("fakeplayer.command.goto.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withArguments(location("location"))
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(gotoCommand::goTo),
                // 不能做成 goto 的子命令: CommandAPI 会把父命令的 [name] 拼到子命令字面量前面,
                // 可选参数后面跟必选字面量会在注册期抛 OptionalArgumentException (build17 启动失败即此)
                command("gotostop")
                    .withPermission(Permission.gotoStop)
                    .withShortDescription("fakeplayer.command.goto.stop.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(gotoCommand::stopGoTo),
                command("tp")
                    .withAliases("tpto")
                    .withPermission(Permission.tp)
                    .withShortDescription("fakeplayer.command.tp.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executesPlayer(teleportCommand::tp),
                command("tphere")
                    .withPermission(Permission.tphere)
                    .withShortDescription("fakeplayer.command.tphere.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executesPlayer(teleportCommand::tphere),
                command("tps")
                    .withPermission(Permission.tps)
                    .withShortDescription("fakeplayer.command.tps.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executesPlayer(teleportCommand::tps),
                command("action")
                    .withPermission(Permission.action)
                    .withShortDescription("fakeplayer.command.action.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(
                        command("once")
                            .withArguments(actionName("action"), fakeplayer("name"))
                            .executes(actionCommand.custom("once")),
                        command("continuous")
                            .withArguments(actionName("action"), fakeplayer("name"))
                            .executes(actionCommand.custom("continuous")),
                        command("interval")
                            .withArguments(
                                actionName("action"), int32("ticks", 1), fakeplayer("name"))
                            .executes(actionCommand.custom("interval")),
                        command("stop")
                            .withArguments(actionName("action"), fakeplayer("name"))
                            .executes(actionCommand.custom("stop"))),
                command("attack")
                    .withPermission(Permission.attack)
                    .withShortDescription("fakeplayer.command.attack.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(newActionCommands(ActionType.ATTACK))
                    .executes(actionCommand.action(ActionType.ATTACK, ActionSetting.once())),
                command("mine")
                    .withPermission(Permission.mine)
                    .withShortDescription("fakeplayer.command.mine.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(newActionCommands(ActionType.MINE))
                    .executes(actionCommand.action(ActionType.MINE, ActionSetting.once())),
                command("use")
                    .withPermission(Permission.use)
                    .withShortDescription("fakeplayer.command.use.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(newActionCommands(ActionType.USE))
                    .executes(actionCommand.action(ActionType.USE, ActionSetting.once())),
                command("jump")
                    .withPermission(Permission.jump)
                    .withShortDescription("fakeplayer.command.jump.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(newActionCommands(ActionType.JUMP))
                    .executes(actionCommand.action(ActionType.JUMP, ActionSetting.once())),
                command("drop")
                    .withPermission(Permission.drop)
                    .withShortDescription("fakeplayer.command.drop.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(newActionCommands(ActionType.DROP_ITEM))
                    .executes(actionCommand.action(ActionType.DROP_ITEM, ActionSetting.once())),
                command("dropstack")
                    .withPermission(Permission.dropstack)
                    .withShortDescription("fakeplayer.command.dropstack.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(newActionCommands(ActionType.DROP_STACK))
                    .executes(actionCommand.action(ActionType.DROP_STACK, ActionSetting.once())),
                command("dropinv")
                    .withPermission(Permission.dropinv)
                    .withShortDescription("fakeplayer.command.dropinv.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(newActionCommands(ActionType.DROP_INVENTORY))
                    .executes(
                        actionCommand.action(ActionType.DROP_INVENTORY, ActionSetting.once())),
                command("sneak")
                    .withPermission(Permission.sneak)
                    .withShortDescription("fakeplayer.command.sneak.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(
                        fakeplayer("name"), literals("sneaking", List.of("true", "false")))
                    .executes(sneakCommand::sneak),
                command("sprint")
                    .withPermission(Permission.sprint)
                    .withShortDescription("fakeplayer.command.sprint.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(
                        fakeplayer("name"), literals("sprinting", List.of("true", "false")))
                    .executes(sprintCommand::sprint),
                command("look")
                    .withPermission(Permission.look)
                    .withShortDescription("fakeplayer.command.look.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(
                        command("north")
                            .withShortDescription("fakeplayer.command.look.north.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand.look(Direction.NORTH)),
                        command("south")
                            .withShortDescription("fakeplayer.command.look.south.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand.look(Direction.SOUTH)),
                        command("west")
                            .withShortDescription("fakeplayer.command.look.west.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand.look(Direction.WEST)),
                        command("east")
                            .withShortDescription("fakeplayer.command.look.east.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand.look(Direction.EAST)),
                        command("up")
                            .withShortDescription("fakeplayer.command.look.up.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand.look(Direction.UP)),
                        command("down")
                            .withShortDescription("fakeplayer.command.look.down.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand.look(Direction.DOWN)),
                        command("at")
                            .withShortDescription("fakeplayer.command.look.at.description")
                            .withArguments(location("location"))
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand::lookAt),
                        command("me")
                            .withShortDescription("fakeplayer.command.look.me.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executesPlayer(rotationCommand::lookMe),
                        command("entity")
                            .withShortDescription("fakeplayer.command.look.entity.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .withSubcommands(newActionCommands(ActionType.LOOK_AT_NEAREST_ENTITY))),
                command("turn")
                    .withPermission(Permission.turn)
                    .withShortDescription("fakeplayer.command.turn.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(
                        command("left")
                            .withShortDescription("fakeplayer.command.turn.left.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand.turn(-90, 0)),
                        command("right")
                            .withShortDescription("fakeplayer.command.turn.right.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand.turn(90, 0)),
                        command("back")
                            .withShortDescription("fakeplayer.command.turn.back.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand.turn(180, 0)),
                        command("to")
                            .withShortDescription("fakeplayer.command.turn.to.description")
                            .withArguments(rotation("rotation"))
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rotationCommand::turnTo)),
                command("move")
                    .withShortDescription("fakeplayer.command.move.description")
                    .withPermission(Permission.move)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(
                        command("forward")
                            .withShortDescription("fakeplayer.command.move.forward.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(moveCommand.move(1, 0)),
                        command("backward")
                            .withShortDescription("fakeplayer.command.move.backward.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(moveCommand.move(-1, 0)),
                        command("left")
                            .withShortDescription("fakeplayer.command.move.left.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(moveCommand.move(0, 1)),
                        command("right")
                            .withShortDescription("fakeplayer.command.move.right.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(moveCommand.move(0, -1)))
                    .executes(moveCommand.move(1, 0)),
                command("follow")
                    .withShortDescription("fakeplayer.command.follow.description")
                    .withPermission(Permission.follow)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withArguments(text("target"))
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(followCommand::start),
                // follow 带可选参数, 不能再挂子命令 (OptionalArgumentException)
                command("followstop")
                    .withShortDescription("fakeplayer.command.followstop.description")
                    .withPermission(Permission.follow)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(followCommand::stop),
                command("mount")
                    .withShortDescription("fakeplayer.command.mount.description")
                    .withPermission(Permission.ride)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(rideCommand::rideVehicle),
                command("dismount")
                    .withShortDescription("fakeplayer.command.dismount.description")
                    .withPermission(Permission.ride)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(rideCommand::stopRiding),
                command("ride")
                    .withShortDescription("fakeplayer.command.ride.description")
                    .withPermission(Permission.ride)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(
                        command("me")
                            .withShortDescription("fakeplayer.command.ride.me.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executesPlayer(rideCommand::rideMe),
                        command("target")
                            .withShortDescription("fakeplayer.command.ride.target.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rideCommand::rideTarget),
                        command("anything")
                            .withShortDescription("fakeplayer.command.ride.anything.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rideCommand::rideAnything),
                        command("vehicle")
                            .withShortDescription("fakeplayer.command.ride.vehicle.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rideCommand::rideVehicle),
                        command("entity")
                            .withShortDescription("fakeplayer.command.ride.entity.description")
                            .withArguments(new EntitySelectorArgument.OneEntity("entity"))
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rideCommand::rideEntity),
                        command("stop")
                            .withShortDescription("fakeplayer.command.ride.stop.description")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(rideCommand::stopRiding)),
                command("swap")
                    .withShortDescription("fakeplayer.command.swap.description")
                    .withPermission(Permission.swap)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(swapCommand::swap),
                command("sleep")
                    .withShortDescription("fakeplayer.command.sleep.description")
                    .withPermission(Permission.sleep)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name", p -> !p.isSleeping()))
                    .executes(sleepCommand::sleep),
                command("wakeup")
                    .withShortDescription("fakeplayer.command.wakeup.description")
                    .withPermission(Permission.wakeup)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name", LivingEntity::isSleeping))
                    .executes(sleepCommand::wakeup),
                // 不能挂在 sleep 下: sleep 带可选参数, 再加子命令会触发 CommandAPI 的
                // OptionalArgumentException (见 build17 的 goto 事故)
                command("autosleep")
                    .withShortDescription("fakeplayer.command.autosleep.description")
                    .withPermission(Permission.autosleep)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(
                        command("on")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(sleepCommand::autosleepOn),
                        command("off")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(sleepCommand::autosleepOff)),
                command("stop")
                    .withShortDescription("fakeplayer.command.stop.description")
                    .withPermission(Permission.stop)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withOptionalArguments(fakeplayer("name"))
                    .executes(stopCommand::stop),
                // 顶层没有可选参数, 才能挂 on/off 子命令
                command("tick")
                    .withShortDescription("fakeplayer.command.tick.description")
                    .withPermission(Permission.tick)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withSubcommands(
                        command("on")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(tickCommand::on),
                        command("off")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(tickCommand::off)),
                command("password")
                    .withShortDescription("fakeplayer.command.password.description")
                    .withPermission(Permission.password)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withArguments(fakeplayer("name"), new GreedyStringArgument("password"))
                    .executes(passwordCommand::setPassword),
                command("changepassword")
                    .withAliases("changepw")
                    .withShortDescription("fakeplayer.command.changepassword.description")
                    .withPermission(Permission.changepassword)
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withArguments(fakeplayer("name"), text("new"))
                    .withOptionalArguments(text("old"))
                    .executes(changepasswordCommand::change),
                command("cmd")
                    .withShortDescription("fakeplayer.command.cmd.description")
                    .withRequirement(CommandSupports::isCmdAvailable)
                    .withArguments(fakeplayer("name"), new FakePlayerCommandArgument("command"))
                    .executes(cmdCommand::cmd),
                command("say")
                    .withShortDescription("fakeplayer.command.say.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withPermission(Permission.say)
                    .executes(
                        (sender, args) -> {
                          LangUtils.send(sender, translatable("fakeplayer.command.say.help"));
                        })
                    .withSubcommands(
                        command("once")
                            .withShortDescription("fakeplayer.command.say.once")
                            .withOptionalArguments(
                                fakeplayerName("name"), new GreedyStringArgument("message"))
                            .executes(sayCommand.say(ActionSetting.once())),
                        command("continuous")
                            .withShortDescription("fakeplayer.command.say.continuous")
                            .withOptionalArguments(
                                fakeplayerName("name"), new GreedyStringArgument("message"))
                            .executes(sayCommand.say(ActionSetting.continuous())),
                        command("interval")
                            .withShortDescription("fakeplayer.command.say.interval")
                            .withOptionalArguments(
                                int32("ticks", 1),
                                fakeplayerName("name"),
                                new GreedyStringArgument("message"))
                            .executes(
                                (sender, args) -> {
                                  int interval = (int) args.getOptional("ticks").orElse(1);
                                  sayCommand
                                      .say(ActionSetting.interval(interval))
                                      .run(sender, args);
                                }),
                        command("stop")
                            .withShortDescription("fakeplayer.command.say.stop")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(sayCommand.say(ActionSetting.stop()))),
                command("aichat")
                    .withShortDescription("fakeplayer.command.aichat.description")
                    .withRequirement(CommandSupports::hasFakeplayer)
                    .withPermission(Permission.aichat)
                    .executes(
                        (sender, args) -> {
                          LangUtils.send(sender, translatable("fakeplayer.command.aichat.help"));
                        })
                    .withSubcommands(
                        command("public")
                            .withShortDescription("fakeplayer.command.aichat.public")
                            .executes(aiChatCommand::publicOnce)
                            .withSubcommands(
                                command("once")
                                    .withOptionalArguments(fakeplayer("name"))
                                    .executes(aiChatCommand::publicOnce),
                                command("continuous")
                                    .withOptionalArguments(fakeplayer("name"))
                                    .executes(aiChatCommand::publicContinuous),
                                command("interval")
                                    .withOptionalArguments(int32("ticks", 20), fakeplayer("name"))
                                    .executes(aiChatCommand::publicContinuous)),
                        command("private")
                            .withShortDescription("fakeplayer.command.aichat.private")
                            .withArguments(new EntitySelectorArgument.OnePlayer("target"))
                            .executes(aiChatCommand::privateOnce)
                            .withSubcommands(
                                command("once")
                                    .withOptionalArguments(fakeplayer("name"))
                                    .executes(aiChatCommand::privateOnce),
                                command("continuous")
                                    .withOptionalArguments(fakeplayer("name"))
                                    .executes(aiChatCommand::privateContinuous),
                                command("interval")
                                    .withOptionalArguments(int32("ticks", 20), fakeplayer("name"))
                                    .executes(aiChatCommand::privateContinuous)),
                        command("stop")
                            .withOptionalArguments(fakeplayer("name"))
                            .executes(aiChatCommand::stop),
                        command("model")
                            .withShortDescription("fakeplayer.command.aichat.model.description")
                            .withPermission(CommandPermission.OP)
                            .withOptionalArguments(new StringArgument("model"))
                            .executes(aiChatCommand::model),
                        command("corpus")
                            .withShortDescription("fakeplayer.command.aichat.corpus.description")
                            .withPermission(CommandPermission.OP)
                            .withSubcommands(
                                command("stats").executes(aiChatCommand::corpusStats),
                                command("clear").executes(aiChatCommand::corpusClear))),
                command("kickall")
                    .withShortDescription("fakeplayer.command.kickall.description")
                    .withPermission(CommandPermission.OP)
                    .executes(kickallCommand::kickall),
                command("killall")
                    .withShortDescription("fakeplayer.command.killall.description")
                    .withPermission(CommandPermission.OP)
                    .executes(killallCommand::killall),
                command("reload")
                    .withShortDescription("fakeplayer.command.reload.description")
                    .withPermission(CommandPermission.OP)
                    .executes(reloadCommand::reload),
                command("reload-translation")
                    .withShortDescription("fakeplayer.command.reload-translation.description")
                    .withPermission(CommandPermission.OP)
                    .executes(reloadCommand::reloadTranslation),
                command("migrate-db")
                    .withShortDescription("fakeplayer.command.migrate.description")
                    .withPermission(CommandPermission.OP)
                    .executes(migrateCommand::migrate),
                command("update")
                    .withShortDescription("fakeplayer.command.update.description")
                    .withPermission(CommandPermission.OP)
                    .executes(updateCommand::check)
                    .withSubcommands(
                        command("check")
                            .withShortDescription("fakeplayer.command.update.check.description")
                            .executes(updateCommand::check),
                        command("downloads")
                            .withShortDescription("fakeplayer.command.update.downloads.description")
                            .executes(updateCommand::downloads),
                        command("changelog")
                            .withShortDescription("fakeplayer.command.update.changelog.description")
                            .executes(updateCommand::changelog),
                        command("config")
                            .withShortDescription("fakeplayer.command.update.config.description")
                            .executes(updateCommand::config)),
                command("version")
                    .withShortDescription("fakeplayer.command.version.description")
                    .executes(versionCommand::version),
                command("script")
                    .withShortDescription("fakeplayer.command.script.description")
                    .withPermission(Permission.script)
                    .withSubcommands(
                        command("run")
                            .withShortDescription("fakeplayer.command.script.run.description")
                            .withArguments(scriptName("name"))
                            .executes(scriptCommand::run),
                        command("list")
                            .withShortDescription("fakeplayer.command.script.list.description")
                            .executes(scriptCommand::list),
                        command("triggers")
                            .withShortDescription("fakeplayer.command.script.triggers.description")
                            .executes(scriptCommand::triggers)),
                command("audit")
                    .withShortDescription("fakeplayer.command.audit.description")
                    .withPermission(Permission.audit)
                    .withSubcommands(
                        command("recent")
                            .withShortDescription("fakeplayer.command.audit.recent.description")
                            .withOptionalArguments(int32("limit", 1, 200))
                            .executes(auditCommand::recent)),
                command("schedule")
                    .withShortDescription("fakeplayer.command.schedule.description")
                    .withPermission(Permission.schedule)
                    .withSubcommands(
                        command("status")
                            .withShortDescription("fakeplayer.command.schedule.status.description")
                            .executes(scheduleCommand::status),
                        command("scene")
                            .withShortDescription("fakeplayer.command.schedule.scene.description")
                            .withArguments(
                                new StringArgument("scene")
                                    .replaceSuggestions(
                                        ArgumentSuggestions.strings(
                                            info ->
                                                Main.getInjector()
                                                    .getInstance(AutoScheduleManager.class)
                                                    .availableScenes()
                                                    .toArray(String[]::new))))
                            .executes(scheduleCommand::scene),
                        command("run")
                            .withShortDescription("fakeplayer.command.schedule.run.description")
                            .executes(scheduleCommand::run)),
                command("sysinfo")
                    .withShortDescription("fakeplayer.command.sysinfo.description")
                    .withPermission(CommandPermission.OP)
                    .executes(sysInfoCommand::sysinfo),
                command("lang")
                    .withShortDescription("fakeplayer.command.lang.description")
                    .withOptionalArguments(CommandSupports.langCode("code"))
                    .executes(langCommand::lang),

                // developer debug
                command("debug")
                    .withPermission(CommandPermission.OP)
                    .withRequirement(sender -> config.isDebug())
                    .withSubcommands(
                        command("send-plugin-message")
                            .withArguments(player("player"), text("channel"), text("message"))
                            .executes(debugCommand::sendPluginMessage)))
            .executesPlayer(fakeplayerGui::openCommand);

    root.withHelp(
        helpLocalizer.translate("fakeplayer.command.fp.short-description"),
        helpLocalizer.translate("fakeplayer.command.fp.full-description"));
    CommandHelpGenerator.generate(root, helpLocalizer);
    allTargetExpansion.apply(root);
    root.register();
  }
}
