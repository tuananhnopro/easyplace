package dev.alice.easyplace;

import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entry point chuẩn của một addon Meteor.
 *
 * <p>Meteor tạo module đúng một lần ở đây, nên {@link EasyPlace} có thể giữ singleton cho mixin
 * dùng lại.
 */
public final class AliceEasyPlaceAddon extends MeteorAddon {
   public static final Logger LOG = LoggerFactory.getLogger("alice-easyplace");
   public static final Category CATEGORY = new Category("Alice");

   @Override
   public void onInitialize() {
      LOG.info("Alice Easy Place (reference build)");
      Modules.get().add(new EasyPlace());
   }

   @Override
   public void onRegisterCategories() {
      Modules.registerCategory(CATEGORY);
   }

   @Override
   public String getPackage() {
      return "dev.alice.easyplace";
   }
}
