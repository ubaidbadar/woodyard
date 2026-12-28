package app.woodyard.feature.settings

import app.woodyard.ui.components.SkeletonFormCards
import app.woodyard.ui.form.SaveButtonBar
import app.woodyard.ui.components.FormCard
import app.woodyard.feature.common.PhotoField
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.KeyboardType
import app.woodyard.data.BusinessDetails
import app.woodyard.data.useLive
import app.woodyard.app.useRepo
import app.woodyard.platform.PhotoKind
import app.woodyard.navigation.LocalRouter
import app.woodyard.ui.form.Form
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SkeletonScreen
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.schema

private const val TITLE = "Business details"

/** The owner changes the business name, phone, office address and logo. */
@Composable
fun BusinessDetailsScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    val existing = useLive { repo.businessDetails() }
    val details = existing.data ?: return SkeletonScreen(TITLE, save = true) { SkeletonFormCards(2, 2) }

    Form(
        defaultValues = mapOf(
            "name" to details.name, "phone" to details.phone,
            "address" to details.officeAddress, "logo" to details.logoPhotoId,
        ),
        schema = schema { required("name", "Type a name") },
        onSubmit = {
            repo.saveBusiness(BusinessDetails(data.string("name"), data.string("phone"), data.string("address"), data.get("logo")))
            router.back()
        },
    ) {
        Screen(
            top = { TopBar(TITLE) },
            bottom = { SaveButtonBar() },
        ) {
            FormCard {
                PhotoField("logo", PhotoKind.Logo, beside = "Logo")
                TextInput(register("name"), "Business name")
            }
            FormCard {
                TextInput(register("phone"), "Phone", keyboard = KeyboardType.Phone, placeholder = "0300 1234567")
                TextInput(register("address"), "Office address", placeholder = "Street, area, city")
            }
        }
    }
}
